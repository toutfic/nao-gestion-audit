package com.calinfo.naoaudit.catalogue.impl;

import com.calinfo.naoaudit.catalogue.OrganisationController;
import com.calinfo.naoaudit.common.exception.ErrorDto;
import com.calinfo.naoaudit.common.exception.ExceptionOriginResolver;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Le formulaire traduit le code public ; le diagnostic de concurrence reste interne au serveur. */
@Slf4j
@Order(0)
@RestControllerAdvice(assignableTypes = OrganisationController.class)
class OrganisationExceptionHandler {
    private final ExceptionReportRegistry reports;
    OrganisationExceptionHandler(ExceptionReportRegistry reports) { this.reports = reports; }

    @ExceptionHandler(OrganisationException.class)
    ResponseEntity<ErrorDto> handle(OrganisationException error) {
        if (log.isDebugEnabled() && reports.isUnreported(error))
            log.debug("Modification du portefeuille refusée [code={}] [exceptionOrigin={}]",
                    error.getCode(), ExceptionOriginResolver.resolve(error), error);
        var status = "catalogue.missing".equals(error.getCode()) ? HttpStatus.NOT_FOUND : HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(new ErrorDto(error.getCode(), error.getArguments()));
    }
}
