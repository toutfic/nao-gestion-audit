package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClientException;

/** Vérifie la reprise d'enregistrement et la coordination des démarrages sur un stockage réel partagé. */
class HealthcheckManagerTest {

    private static final String JOB = "COMMANDES_EXPORT";
    private static final String UUID = "50f54006-758b-4b69-bf0b-098b112364d2";
    private static final RemoteHealthcheck CHECK = new RemoteHealthcheck(
            JOB, "note exploitation", "https://monitor.invalid/ping/" + UUID);

    @Test
    void reprendApresPanneDeSupervisionSansFaireEchouerLeDemarrage() {
        DataSource database = HealthcheckTestDatabase.create();
        HealthcheckProperties properties = properties();
        HealthcheckService registry = new JdbcHealthcheckService(new JdbcTemplate(database), properties);
        HealthcheckClient client = mock(HealthcheckClient.class);
        when(client.listChecks()).thenThrow(new RestClientException("indisponible"))
                .thenReturn(List.of(CHECK));
        HealthcheckManager manager = new HealthcheckManager(
                registry, client, properties, HealthcheckTestDatabase.lockProvider(database));

        assertThatCode(manager::registerAll).doesNotThrowAnyException();
        assertThat(registry.getUuidFromName(JOB)).isEmpty();

        manager.registerAll();

        assertThat(registry.getUuidFromName(JOB)).contains(UUID);
        verify(client).updateLaunchUrl(eq(CHECK), eq("https://application.invalid/healthchecks/" + UUID + "/launch"));
    }

    @Test
    void creeEtConserveLeCheckDistantQuandLeCatalogueEstVide() {
        DataSource database = HealthcheckTestDatabase.create();
        HealthcheckProperties properties = properties();
        HealthcheckService registry = new JdbcHealthcheckService(new JdbcTemplate(database), properties);
        HealthcheckClient client = mock(HealthcheckClient.class);
        when(client.listChecks()).thenReturn(List.of());
        when(client.createCheck(JOB)).thenReturn(CHECK);

        new HealthcheckManager(registry, client, properties,
                HealthcheckTestDatabase.lockProvider(database)).registerAll();

        assertThat(registry.getNameFromUuid(UUID)).contains(JOB);
        verify(client).createCheck(JOB);
        verify(client).updateLaunchUrl(eq(CHECK), any(String.class));
    }

    @Test
    void uneDeuxiemeInstanceNeCreePasDeCheckPendantUnEnregistrement() throws Exception {
        DataSource database = HealthcheckTestDatabase.create();
        HealthcheckProperties properties = properties();
        HealthcheckService registry = new JdbcHealthcheckService(new JdbcTemplate(database), properties);
        HealthcheckClient firstClient = mock(HealthcheckClient.class);
        HealthcheckClient secondClient = mock(HealthcheckClient.class);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(firstClient.listChecks()).thenAnswer(call -> {
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Le test n'a pas libéré l'enregistrement");
            }
            return List.of(CHECK);
        });
        HealthcheckManager first = new HealthcheckManager(registry, firstClient, properties,
                HealthcheckTestDatabase.lockProvider(database));
        HealthcheckManager second = new HealthcheckManager(registry, secondClient, properties,
                HealthcheckTestDatabase.lockProvider(database));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> running = executor.submit(first::registerAll);
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();

            second.registerAll();
            verifyNoInteractions(secondClient);

            release.countDown();
            running.get(5, TimeUnit.SECONDS);
            assertThat(registry.getUuidFromName(JOB)).contains(UUID);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private static HealthcheckProperties properties() {
        HealthcheckProperties properties = new HealthcheckProperties();
        properties.setNames(List.of(JOB));
        properties.setPublicBaseUrl(URI.create("https://application.invalid"));
        return properties;
    }
}
