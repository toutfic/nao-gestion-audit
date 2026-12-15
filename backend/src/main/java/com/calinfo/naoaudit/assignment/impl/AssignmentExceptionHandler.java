package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AssignmentController;
import com.calinfo.naoaudit.assignment.AssignmentException;

import com.calinfo.naoaudit.common.exception.ErrorDto;
import com.calinfo.naoaudit.common.exception.ExceptionDiagnostic;
import com.calinfo.naoaudit.common.exception.ExceptionOriginResolver;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Conserve les statuts attendus du client et ne lui transmet que le code métier stable. */
@Slf4j
@Order(0)
@RestControllerAdvice(basePackageClasses = AssignmentController.class)
class AssignmentExceptionHandler {
    private final ExceptionReportRegistry reports;

    AssignmentExceptionHandler(ExceptionReportRegistry reports) {
        this.reports = reports;
    }

    @ExceptionHandler(AssignmentException.class)
    ResponseEntity<ErrorDto> handle(AssignmentException error) {
        if ("audit.file.scanner-unavailable".equals(error.getCode())) {
            // L'exploitation doit voir l'interruption à son niveau normal. Les détails réseau et les noms
            // de pièces sont exclus du diagnostic et la réponse publique conserve le code réessayable.
            if (reports.isUnreported(error)) log.error("Analyse des pièces indisponible [exceptionOrigin={}]",
                    ExceptionOriginResolver.resolve(error), ExceptionDiagnostic.withoutMessages(error));
        } else if (log.isDebugEnabled() && reports.isUnreported(error)) {
            log.debug("Décision de gestion d’audit refusée [code={}] [exceptionOrigin={}]",
                    error.getCode(), ExceptionOriginResolver.resolve(error), error);
        }
        HttpStatus status = switch (error.getCode()) {
            case "audit.registry.not-filed" -> HttpStatus.CONFLICT;
            case "audit.not-found" -> HttpStatus.NOT_FOUND;
            case "audit.receipt.changed", "audit.receipt.schema.changed", "audit.document.unavailable", "audit.request.unavailable" -> HttpStatus.CONFLICT;
            case "audit.file.too-large" -> HttpStatus.CONTENT_TOO_LARGE;
            case "audit.file.type" -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case "audit.file.detected" -> HttpStatus.UNPROCESSABLE_CONTENT;
            case "audit.file.scanner-unavailable" -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(new ErrorDto(error.getCode(), error.getArguments()));
    }
}
