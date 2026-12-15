package com.calinfo.naoaudit.config;

import com.calinfo.naoaudit.common.exception.ErrorDto;
import com.calinfo.naoaudit.common.exception.ExceptionDiagnostic;
import com.calinfo.naoaudit.common.exception.ExceptionOriginResolver;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Les refus de session et de CSRF surviennent avant le contrôleur MVC. Angular reçoit donc ici
 * la même enveloppe d'erreur que pour une décision métier. L'entrée OIDC reste un lien volontaire.
 */
@Slf4j
@Component
class SessionFailureHandler implements AuthenticationEntryPoint, AccessDeniedHandler {
    private final ObjectMapper json;
    private final ExceptionReportRegistry reports;

    SessionFailureHandler(ObjectMapper json, ExceptionReportRegistry reports) {
        this.json = json;
        this.reports = reports;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException failure)
            throws IOException {
        write(response, HttpStatus.UNAUTHORIZED, "identity.required", failure);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException failure)
            throws IOException {
        write(response, HttpStatus.FORBIDDEN, "identity.forbidden", failure);
    }

    private void write(HttpServletResponse response, HttpStatus status, String code, RuntimeException failure)
            throws IOException {
        // Une exception CSRF peut contenir le jeton reçu. Le diagnostic garde les piles sans les messages.
        if (log.isDebugEnabled() && reports.isUnreported(failure)) {
            log.debug("Refus de sécurité [code={}] [exceptionOrigin={}]",
                    code, ExceptionOriginResolver.resolve(failure), ExceptionDiagnostic.withoutMessages(failure));
        }
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        // Le conteneur reste propriétaire du flux ; le diagnostic et les jetons ne quittent pas le serveur.
        response.getOutputStream().write(json.writeValueAsBytes(new ErrorDto(code, new Object[0])));
    }
}
