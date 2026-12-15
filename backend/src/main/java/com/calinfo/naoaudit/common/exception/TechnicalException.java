package com.calinfo.naoaudit.common.exception;

import java.io.Serial;

/**
 * Signale une panne technique en conservant la cause pour le diagnostic serveur.
 * Le message interne ne devient jamais un paramètre du contrat d'erreur HTTP.
 */
public class TechnicalException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public TechnicalException(String message) {
        this(message, null);
    }

    public TechnicalException(String message, Throwable cause) {
        super(message, cause);
    }
}
