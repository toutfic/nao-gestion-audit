package com.calinfo.naoaudit.common.exception;

/**
 * Identifie la première classe de la pile reçue pour distinguer les échecs
 * traités par un même handler. Ce repère ne remplace ni le logger local ni
 * la pile complète. Une exception sans pile garde une origine inconnue.
 * Ne lit ni le message de l'exception ni les données de la requête.
 */
public final class ExceptionOriginResolver {

    private ExceptionOriginResolver() {
    }

    public static String resolve(Throwable exception) {
        StackTraceElement[] trace = exception.getStackTrace();
        return trace.length == 0 ? "unknown" : trace[0].getClassName();
    }
}
