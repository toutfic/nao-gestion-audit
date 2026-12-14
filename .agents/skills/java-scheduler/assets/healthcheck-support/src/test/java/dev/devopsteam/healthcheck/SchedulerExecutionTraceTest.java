package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * Protège la corrélation des invocations sans dépendre de l'activation du healthcheck.
 * Un thread réutilisé ou un appel imbriqué ne doit pas confondre deux traitements.
 */
class SchedulerExecutionTraceTest {

    @Test
    void restaureLeContexteParentEtSupprimeLeContexteUneFoisLaPileVide() {
        String parent = SchedulerExecutionTrace.begin();
        String child = SchedulerExecutionTrace.begin();

        assertThat(UUID.fromString(parent).toString()).isEqualTo(parent);
        assertThat(UUID.fromString(child).toString()).isEqualTo(child);
        assertThat(child).isNotEqualTo(parent);
        assertThat(SchedulerExecutionTrace.end()).isEqualTo(child);
        assertThat(SchedulerExecutionTrace.end()).isEqualTo(parent);
        // Une lecture terminale reste inoffensive : elle ne masque jamais l'erreur métier.
        assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
    }

    @Test
    void unWorkerReutiliseNeConservePasLeContexteDuTraitementEnErreur() throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            Future<String> failedRun = worker.submit(() -> {
                String id = SchedulerExecutionTrace.begin();
                IllegalArgumentException expected = new IllegalArgumentException("Erreur métier attendue");
                assertThatThrownBy(() -> {
                    try {
                        throw expected;
                    } finally {
                        assertThat(SchedulerExecutionTrace.end()).isEqualTo(id);
                    }
                }).isSameAs(expected);
                assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
                return id;
            });
            String failedId = failedRun.get(5, TimeUnit.SECONDS);
            Future<String> nextRun = worker.submit(() -> {
                String id = SchedulerExecutionTrace.begin();
                assertThat(SchedulerExecutionTrace.end()).isEqualTo(id);
                assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
                return id;
            });
            assertThat(nextRun.get(5, TimeUnit.SECONDS)).isNotEqualTo(failedId);
        } finally {
            worker.shutdownNow();
        }
    }

    @Test
    void deuxThreadsConserventLeurIdentifiantMemeQuandLesFinsNeSuiventPasLordreDesDebuts() throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch firstFinished = new CountDownLatch(1);
        try {
            Future<String> first = workers.submit(() -> {
                String id = SchedulerExecutionTrace.begin();
                firstStarted.countDown();
                try {
                    assertThat(secondStarted.await(5, TimeUnit.SECONDS)).isTrue();
                    assertThat(SchedulerExecutionTrace.end()).isEqualTo(id);
                    assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
                    return id;
                } finally {
                    firstFinished.countDown();
                }
            });
            Future<String> second = workers.submit(() -> {
                assertThat(firstStarted.await(5, TimeUnit.SECONDS)).isTrue();
                String id = SchedulerExecutionTrace.begin();
                secondStarted.countDown();
                assertThat(firstFinished.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(SchedulerExecutionTrace.end()).isEqualTo(id);
                assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
                return id;
            });
            assertThat(second.get(5, TimeUnit.SECONDS)).isNotEqualTo(first.get(5, TimeUnit.SECONDS));
        } finally {
            firstStarted.countDown();
            secondStarted.countDown();
            firstFinished.countDown();
            workers.shutdownNow();
        }
    }
}
