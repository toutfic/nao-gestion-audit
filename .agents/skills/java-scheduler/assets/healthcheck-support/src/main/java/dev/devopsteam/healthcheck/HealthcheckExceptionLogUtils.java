/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Map;
import org.slf4j.Logger;

/**
 * Centralise les traces des captures techniques qui disposent d'une alternative.
 * Les clients HTTP et JDBC peuvent placer URL, paramètres ou corps dans leurs
 * exceptions : seul un diagnostic détaché et expurgé est transmis au logger.
 * Le message donné par l'appelant doit lui-même être un libellé de confiance,
 * sans concaténation de données distantes ni de valeurs de configuration.
 *
 * L'expurgation retire tous les messages et champs propres aux exceptions et
 * préserve uniquement leurs noms de classes, frames, causes et suppressed.
 * Les frames sont des métadonnées du code : elles ne sont pas analysées pour
 * retirer une donnée qu'un producteur aurait artificiellement inscrite dans
 * un nom de classe, méthode ou fichier. Ce diagnostic n'est ni l'exception
 * originale, ni une garantie générale de nettoyage de tout texte arbitraire.
 */
public final class HealthcheckExceptionLogUtils {

    private HealthcheckExceptionLogUtils() {
    }

    /** Trace une prise en charge normale avec sa structure d'erreur, sans données brutes. */
    public static void handled(Logger logger, String message, Throwable failure) {
        logger.debug(message, diagnostic(failure));
    }

    /**
     * Rend visible la poursuite alternative sans stack trace au niveau WARN.
     * Le diagnostic complet, expurgé, reste disponible seulement en DEBUG.
     */
    public static void recovered(Logger logger, String message, Throwable failure) {
        handled(logger, message, failure);
        logger.warn(message);
    }

    /**
     * Copie la structure sans messages, valeurs ou références aux exceptions originales.
     * La table d'identité et le parcours itératif préservent les références partagées
     * et les cycles sans récursion ; un Throwable absent produit un diagnostic vide.
     * Les RuntimeException retournées sont des supports natifs de diagnostic,
     * pas une cinquième famille d'exception applicative.
     */
    public static RuntimeException diagnostic(Throwable failure) {
        if (failure == null) {
            RuntimeException absent = new RuntimeException("Diagnostic indisponible : exception absente.");
            absent.setStackTrace(new StackTraceElement[0]);
            return absent;
        }
        Map<Throwable, RuntimeException> copies = new IdentityHashMap<>();
        ArrayDeque<Throwable> pending = new ArrayDeque<>();
        RuntimeException root = copyOf(failure, copies, pending);
        while (!pending.isEmpty()) {
            Throwable original = pending.removeFirst();
            RuntimeException copy = copies.get(original);
            Throwable cause = original.getCause();
            if (cause != null && cause != original) {
                copy.initCause(copyOf(cause, copies, pending));
            }
            for (Throwable suppressed : original.getSuppressed()) {
                if (suppressed != original) {
                    copy.addSuppressed(copyOf(suppressed, copies, pending));
                }
            }
        }
        return root;
    }

    private static RuntimeException copyOf(Throwable original,
            Map<Throwable, RuntimeException> copies, ArrayDeque<Throwable> pending) {
        RuntimeException existing = copies.get(original);
        if (existing != null) {
            return existing;
        }
        RuntimeException copy = new RuntimeException("Type d'origine : " + original.getClass().getName());
        copy.setStackTrace(original.getStackTrace());
        copies.put(original, copy);
        pending.addLast(original);
        return copy;
    }
}
