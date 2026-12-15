package com.calinfo.naoaudit.common.exception;

import jakarta.persistence.PersistenceException;
import jakarta.servlet.ServletException;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.multipart.MultipartException;

/**
 * Prépare le Throwable destiné au logger du handler ou du service de reprise. Le binding HTTP,
 * la sécurité et les pilotes SQL peuvent recopier des entrées utilisateur dans leurs messages.
 * Une enveloppe ou une exception supprimée de ces familles impose l'expurgation de tout le graphe :
 * le message d'un parent peut déjà contenir celui de son enfant. Le registre de déduplication
 * et le résolveur d'origine travaillent toujours sur l'exception originale.
 */
public final class ExceptionDiagnostic {
    private ExceptionDiagnostic() {
    }

    /** Conserve l'exception métier ou technique ordinaire avec son message et ses causes. */
    public static Throwable forLog(Throwable failure) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Throwable> pending = new ArrayDeque<>();
        pending.add(failure);
        while (!pending.isEmpty()) {
            Throwable current = pending.removeFirst();
            if (!visited.add(current)) continue;
            if (current instanceof ErrorResponse || current instanceof ServletException
                    || current instanceof TypeMismatchException || current instanceof BindException
                    || current instanceof HttpMessageConversionException || current instanceof MultipartException
                    || current instanceof AuthenticationException || current instanceof AccessDeniedException
                    || current instanceof SQLException || current instanceof PersistenceException
                    || current instanceof DataAccessException) {
                return withoutMessages(failure);
            }
            if (current.getCause() != null) pending.addLast(current.getCause());
            Collections.addAll(pending, current.getSuppressed());
        }
        return failure;
    }

    /**
     * Copie uniquement les noms de classes et les piles, sans lire les messages ni les champs
     * propres aux exceptions. Le parcours itératif par identité préserve causes partagées,
     * exceptions supprimées et cycles, sans récursion ni mutation du diagnostic original.
     */
    public static Throwable withoutMessages(Throwable failure) {
        Map<Throwable, Throwable> copies = new IdentityHashMap<>();
        Deque<Throwable> pending = new ArrayDeque<>();
        Throwable root = copyOf(failure, copies, pending);
        while (!pending.isEmpty()) {
            Throwable original = pending.removeFirst();
            Throwable copy = copies.get(original);
            Throwable cause = original.getCause();
            if (cause != null && cause != original) {
                copy.initCause(copyOf(cause, copies, pending));
            }
            for (Throwable suppressed : original.getSuppressed()) {
                if (suppressed != original) copy.addSuppressed(copyOf(suppressed, copies, pending));
            }
        }
        return root;
    }

    private static Throwable copyOf(Throwable original, Map<Throwable, Throwable> copies, Deque<Throwable> pending) {
        return copies.computeIfAbsent(original, value -> {
            Throwable copy = new Throwable(value.getClass().getName());
            copy.setStackTrace(value.getStackTrace());
            pending.addLast(value);
            return copy;
        });
    }
}
