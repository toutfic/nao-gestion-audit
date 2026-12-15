package com.calinfo.naoaudit.common.exception;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Réserve une seule trace ERROR quand un même échec traverse plusieurs frontières,
 * par exemple du worker Async au handler HTTP via un Future. Le composant ne
 * journalise rien. Chaque classe garde son propre logger et son site d'appel.
 * Les causes sont comparées par identité, sans retenir les exceptions en mémoire.
 * Une prise en charge DEBUG ou WARN ne bloque jamais une escalade en ERROR.
 */
@Component
public final class ExceptionReportRegistry {

    private final Object failureMonitor = new Object();
    private final ReferenceQueue<Throwable> collectedFailures = new ReferenceQueue<>();
    private final Set<FailureReference> reportedFailures = new HashSet<>();

    /** Une trace de diagnostic reste possible tant qu'aucun ERROR ne couvre cette cause. */
    public boolean isUnreported(Throwable exception) {
        synchronized (failureMonitor) {
            return shouldLog(exception, false);
        }
    }

    /** Réserve atomiquement l'émission de l'ERROR au premier appelant. */
    public boolean claimFailure(Throwable exception) {
        synchronized (failureMonitor) {
            return shouldLog(exception, true);
        }
    }

    /** Sous le verrou, purger les références libérées et parcourir les causes sans boucle. */
    private boolean shouldLog(Throwable exception, boolean markFailure) {
        Reference<? extends Throwable> collected;
        while ((collected = collectedFailures.poll()) != null) {
            reportedFailures.remove(collected);
        }
        Set<Throwable> causes = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = exception;
        while (current != null && causes.add(current)) {
            current = current.getCause();
        }
        for (Throwable cause : causes) {
            if (reportedFailures.contains(new FailureReference(cause, null))) {
                return false;
            }
        }
        if (markFailure) {
            for (Throwable cause : causes) {
                reportedFailures.add(new FailureReference(cause, collectedFailures));
            }
        }
        return true;
    }

    /** La clé garde un hash d'identité stable après libération du référent. */
    private static final class FailureReference extends WeakReference<Throwable> {

        private final int identityHash;

        private FailureReference(Throwable exception, ReferenceQueue<Throwable> queue) {
            super(exception, queue);
            this.identityHash = System.identityHashCode(exception);
        }

        @Override
        public int hashCode() {
            return identityHash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            Throwable referent = get();
            return referent != null && other instanceof FailureReference reference
                    && referent == reference.get();
        }
    }
}
