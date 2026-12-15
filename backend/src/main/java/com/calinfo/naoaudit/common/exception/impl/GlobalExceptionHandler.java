package com.calinfo.naoaudit.common.exception.impl;

import com.calinfo.naoaudit.common.exception.ApplicationSecurityException;
import com.calinfo.naoaudit.common.exception.BusinessException;
import com.calinfo.naoaudit.common.exception.ErrorDto;
import com.calinfo.naoaudit.common.exception.ErrorException;
import com.calinfo.naoaudit.common.exception.ExceptionDiagnostic;
import com.calinfo.naoaudit.common.exception.ExceptionOriginResolver;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import com.calinfo.naoaudit.common.exception.TechnicalException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.jspecify.annotations.Nullable;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Renvoie au front interne un ErrorDto sans divulguer les diagnostics.
 * Les traitements propres à un domaine gardent la priorité sur ce dernier recours.
 * Spring conserve ses statuts et en-têtes protocolaires : JSON/paramètres invalides
 * restent 400, une méthode interdite reste 405 avec Allow, etc.
 * Le client reçoit les codes et paramètres publics et choisit sa traduction.
 * Ce handler ne dépend ni d'un catalogue serveur ni de la locale de la requête.
 * L'authentification et son éventuel 401 restent au mécanisme de sécurité du projet.
 * Les exceptions Spring Security et les statuts déclarés par ResponseStatus sont
 * délégués aux mécanismes existants en relançant l'exception originale.
 */
@Slf4j
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final ExceptionReportRegistry reports;

    public GlobalExceptionHandler(ExceptionReportRegistry reports) {
        this.reports = reports;
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorDto> handleBusiness(BusinessException exception) {
        logRejection("Refus métier : " + exception.getCode(), exception);
        return ResponseEntity.badRequest().body(
                body(exception.getCode(), exception.getArguments()));
    }

    @ExceptionHandler(ApplicationSecurityException.class)
    public ResponseEntity<ErrorDto> handleSecurity(ApplicationSecurityException exception) {
        logRejection("Autorisation refusée : " + exception.getCode(), exception);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                body(exception.getCode(), exception.getArguments()));
    }

    @ExceptionHandler(TechnicalException.class)
    public ResponseEntity<ErrorDto> handleTechnical(TechnicalException exception) {
        return failed(exception, "error.technical");
    }

    @ExceptionHandler(ErrorException.class)
    public ResponseEntity<ErrorDto> handleInvariant(ErrorException exception) {
        return failed(exception, "error.unexpected");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorDto> handleUnexpected(Exception exception) throws Exception {
        if (isSpringSecurityFailure(exception)) {
            // Seul le routage est tracé ici ; le filtre de sécurité qualifie et expurge le refus.
            if (log.isDebugEnabled() && reports.isUnreported(exception)) {
                log.debug("Traitement HTTP délégué au filtre de sécurité [motif=exception de sécurité dans la chaîne]");
            }
            throw exception;
        }
        ResponseStatus declaredStatus = findResponseStatus(exception);
        if (declaredStatus != null) {
            String message = "Statut HTTP déclaré : " + declaredStatus.code().value();
            if (declaredStatus.code().is5xxServerError()) {
                logFailure(message, exception);
            } else {
                logRejection(message, exception);
            }
            // Le resolver Spring conserve le statut, la raison et ses règles de réponse.
            throw exception;
        }
        return failed(exception, "error.unexpected");
    }

    /**
     * Supprime le WARN spécifique 405 de la classe parente au profit de la politique
     * DEBUG commune, en conservant les en-têtes calculés par Spring.
     */
    @Override
    @Nullable
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(exception, null, headers, status, request);
    }

    /**
     * Remplace le corps technique de Spring, sans reclasser ses erreurs HTTP.
     * Les erreurs d'entrée sont DEBUG ; les erreurs serveur sont ERROR seulement.
     * La classe parente conserve la gestion d'une réponse déjà engagée.
     */
    @Override
    @Nullable
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, @Nullable Object ignoredBody, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        String code;
        if (status.is5xxServerError()) {
            logFailure("Échec HTTP du framework : " + status.value(), exception);
            code = "error.unexpected";
        } else {
            logRejection("Requête HTTP refusée : " + status.value(), exception);
            code = status.value() == 400 ? "error.invalid-request" : "error.request";
        }
        return super.handleExceptionInternal(exception, body(code, new Object[0]), headers, status, request);
    }

    /** La réponse 500 livre uniquement le code public ; le diagnostic reste sous la catégorie de ce handler. */
    private ResponseEntity<ErrorDto> failed(Exception exception, String code) {
        logFailure("Échec de la requête HTTP.", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(body(code, new Object[0]));
    }

    /** Un refus peut encore remonter comme panne : la trace DEBUG ne réserve aucun ERROR. */
    private void logRejection(String message, Throwable failure) {
        if (log.isDebugEnabled() && reports.isUnreported(failure)) {
            log.debug("{} [exceptionOrigin={}]", message, ExceptionOriginResolver.resolve(failure),
                    ExceptionDiagnostic.forLog(failure));
        }
    }

    /** La réservation porte sur l'original, même si une exception du pilote doit être expurgée pour le log. */
    private void logFailure(String message, Throwable failure) {
        if (log.isErrorEnabled() && reports.claimFailure(failure)) {
            log.error("{} [exceptionOrigin={}]", message, ExceptionOriginResolver.resolve(failure),
                    ExceptionDiagnostic.forLog(failure));
        }
    }

    /**
     * Rend à la chaîne Spring Security ses propres refus, même enveloppés par un appel métier.
     * Les réponses correspondantes sont écrites par SessionFailureHandler.
     */
    private boolean isSpringSecurityFailure(Throwable exception) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = exception;
        while (current != null && visited.add(current)) {
            if (current instanceof AuthenticationException || current instanceof AccessDeniedException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /** Suit les causes Exception comme le resolver ResponseStatus de Spring. */
    @Nullable
    private ResponseStatus findResponseStatus(Exception exception) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = exception;
        while (current instanceof Exception && visited.add(current)) {
            ResponseStatus annotation = AnnotatedElementUtils.findMergedAnnotation(
                    current.getClass(), ResponseStatus.class);
            if (annotation != null) {
                return annotation;
            }
            current = current.getCause();
        }
        return null;
    }

    /** Aucune traduction serveur : la locale du client ne modifie pas ce contrat. */
    private ErrorDto body(String code, Object[] arguments) {
        return new ErrorDto(code, arguments);
    }
}
