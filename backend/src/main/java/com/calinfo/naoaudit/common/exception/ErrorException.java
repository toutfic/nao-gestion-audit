package com.calinfo.naoaudit.common.exception;

import java.io.Serial;

/**
 * Signale une branche supposée impossible ou un invariant de programmation rompu.
 * Cette exception reste une RuntimeException, distincte des Error de la JVM ;
 * elle n'arrête jamais automatiquement l'instance applicative.
 * Son diagnostic interne n'est pas exposé dans la réponse HTTP.
 */
public class ErrorException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public ErrorException(String message) {
        this(message, null);
    }

    public ErrorException(String message, Throwable cause) {
        super(message, cause);
    }
}
