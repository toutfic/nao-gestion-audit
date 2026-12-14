package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Exerce de vrais proxys Spring et deux providers JDBC indépendants sur la même base.
 * Les latches représentent une exécution métier encore active, sans temporisation arbitraire.
 */
class SchedulerExecutionIntegrationTest {

    private static final String JOB = "COMMANDES_EXPORT";
    private static final String UUID = "50f54006-758b-4b69-bf0b-098b112364d2";

    @Test
    void laRelanceDunAutreNoeudRespecteLeVerrouEtNeProduitPasDeFauxPings() throws Exception {
        DataSource sharedDatabase = HealthcheckTestDatabase.create();
        Execution firstExecution = new Execution(true);
        Execution secondExecution = new Execution(false);
        HealthcheckClient firstClient = mock(HealthcheckClient.class);
        HealthcheckClient secondClient = mock(HealthcheckClient.class);
        ExecutorService executor = Executors.newSingleThreadExecutor();

        try (SchedulerLogs logs = new SchedulerLogs();
             AnnotationConfigApplicationContext first = context(sharedDatabase, firstExecution,
                     registry(), firstClient);
             AnnotationConfigApplicationContext second = context(sharedDatabase, secondExecution,
                     registry(), secondClient)) {
            Future<?> running = executor.submit(() -> first.getBean(TestScheduler.class).run());
            assertThat(firstExecution.entered.await(5, TimeUnit.SECONDS)).isTrue();

            // L'événement utilise le scheduler injecté dans le listener du deuxième nœud.
            second.publishEvent(new HealthcheckEvent(JOB));
            assertThat(secondExecution.calls.get()).isZero();
            verifyNoInteractions(secondClient);
            // Seule l'exécution ayant acquis le verrou annonce son début.
            assertThat(logs.events()).hasSize(1);

            firstExecution.release.countDown();
            running.get(5, TimeUnit.SECONDS);
            verify(firstClient).ping(UUID, PingPhase.START);
            verify(firstClient).ping(UUID, PingPhase.SUCCESS);

            // Après libération, le même chemin de relance peut effectivement traiter le job.
            second.publishEvent(new HealthcheckEvent(JOB));
            assertThat(firstExecution.calls.get()).isEqualTo(1);
            assertThat(secondExecution.calls.get()).isEqualTo(1);
            verify(secondClient).ping(UUID, PingPhase.START);
            verify(secondClient).ping(UUID, PingPhase.SUCCESS);
            assertThat(logs.events()).hasSize(4);
            String firstId = assertCorrelatedLogs(logs.events().subList(0, 2));
            String secondId = assertCorrelatedLogs(logs.events().subList(2, 4));
            assertThat(secondId).isNotEqualTo(firstId);
        } finally {
            firstExecution.release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void propageLaMemeErreurMetierMemeSiLesNotificationsEchouent() {
        Execution execution = new Execution(false);
        RuntimeException businessFailure = new IllegalArgumentException("Erreur métier attendue");
        execution.failure = businessFailure;
        HealthcheckClient client = mock(HealthcheckClient.class);
        doThrow(new IllegalStateException("Supervision indisponible")).when(client).ping(any(), any());

        try (SchedulerLogs logs = new SchedulerLogs();
             AnnotationConfigApplicationContext node = context(
                HealthcheckTestDatabase.create(), execution, registry(), client)) {
            assertThatThrownBy(() -> node.getBean(TestScheduler.class).run()).isSameAs(businessFailure);
            assertThat(execution.calls.get()).isEqualTo(1);
            verify(client).ping(UUID, PingPhase.START);
            verify(client).ping(UUID, PingPhase.FAILURE);
            // La fin signale la sortie, y compris en erreur, sans annoncer un succès.
            assertCorrelatedLogs(logs.events());
            assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
        }
    }

    @Test
    void unePanneDuRegistreNEmpechePasLeMetierEtNeMasquePasSonErreur() {
        Execution execution = new Execution(false);
        RuntimeException businessFailure = new IllegalArgumentException("Erreur métier attendue");
        execution.failure = businessFailure;
        HealthcheckService registry = mock(HealthcheckService.class);
        when(registry.getUuidFromName(JOB)).thenThrow(new IllegalStateException("Registre indisponible"));
        HealthcheckClient client = mock(HealthcheckClient.class);

        try (AnnotationConfigApplicationContext node = context(
                HealthcheckTestDatabase.create(), execution, registry, client)) {
            assertThatThrownBy(() -> node.getBean(TestScheduler.class).run()).isSameAs(businessFailure);
            assertThat(execution.calls.get()).isEqualTo(1);
            verifyNoInteractions(client);
        }
    }

    @Test
    void traceChaqueExecutionHorsTransactionEtDelegueLaTransactionAuService() {
        Execution execution = new Execution(false);
        try (SchedulerLogs logs = new SchedulerLogs();
             AnnotationConfigApplicationContext node = context(
                     HealthcheckTestDatabase.create(), execution, registry(), mock(HealthcheckClient.class))) {
            node.getBean(TestScheduler.class).run();
            node.getBean(TestScheduler.class).run();

            assertThat(execution.calls.get()).isEqualTo(2);
            assertThat(execution.transactionInScheduler).isFalse();
            assertThat(execution.transactionInService).isTrue();
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(logs.events()).hasSize(4);
            String firstId = assertCorrelatedLogs(logs.events().subList(0, 2));
            String secondId = assertCorrelatedLogs(logs.events().subList(2, 4));
            assertThat(secondId).isNotEqualTo(firstId);
            assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
        }
    }

    @Test
    void refuseUneTransactionAppelanteAvantLeMetierEtTraceQuandMemeLaFin() {
        DataSource database = HealthcheckTestDatabase.create();
        Execution execution = new Execution(false);
        TransactionTemplate callerTransaction = new TransactionTemplate(new DataSourceTransactionManager(database));

        try (SchedulerLogs logs = new SchedulerLogs();
             AnnotationConfigApplicationContext node = context(
                     database, execution, registry(), mock(HealthcheckClient.class))) {
            // Une méthode non annotée peut néanmoins hériter de la transaction de son appelant.
            assertThatThrownBy(() -> callerTransaction.executeWithoutResult(
                    status -> node.getBean(TestScheduler.class).run()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("hors transaction");
            assertThat(execution.calls.get()).isZero();
            assertCorrelatedLogs(logs.events());
            assertThat(SchedulerExecutionTrace.end()).isEqualTo("absent");
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        }
    }

    /** Compare les identifiants réellement écrits, plutôt que la forme textuelle du modèle. */
    private static String assertCorrelatedLogs(List<ILoggingEvent> events) {
        assertThat(events).hasSize(2);
        assertThat(events).extracting(ILoggingEvent::getLevel).containsExactly(Level.INFO, Level.INFO);
        assertThat(events.get(0).getFormattedMessage()).startsWith("Début du scheduler " + JOB);
        assertThat(events.get(1).getFormattedMessage()).startsWith("Fin du scheduler " + JOB);
        String startedId = (String) events.get(0).getArgumentArray()[1];
        String finishedId = (String) events.get(1).getArgumentArray()[1];
        assertThat(java.util.UUID.fromString(startedId).toString()).isEqualTo(startedId);
        assertThat(finishedId).isEqualTo(startedId);
        return startedId;
    }

    private static HealthcheckService registry() {
        HealthcheckService registry = mock(HealthcheckService.class);
        when(registry.getUuidFromName(JOB)).thenReturn(Optional.of(UUID));
        return registry;
    }

    private static AnnotationConfigApplicationContext context(DataSource database, Execution execution,
            HealthcheckService registry, HealthcheckClient client) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.registerBean(DataSource.class, () -> database);
        context.registerBean(Execution.class, () -> execution);
        context.registerBean(HealthcheckService.class, () -> registry);
        context.registerBean(HealthcheckClient.class, () -> client);
        context.register(ProxyConfiguration.class);
        context.refresh();
        return context;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @EnableSchedulerLock(defaultLockAtMostFor = "PT1M", order = Ordered.LOWEST_PRECEDENCE - 1)
    @EnableTransactionManagement
    static class ProxyConfiguration {
        @Bean
        LockProvider lockProvider(DataSource database) {
            return HealthcheckTestDatabase.lockProvider(database);
        }

        @Bean
        SchedulerInterceptor interceptor(HealthcheckService registry, HealthcheckClient client) {
            return new SchedulerInterceptor(registry, client);
        }

        @Bean
        TestScheduler scheduler(Execution execution, TransactionalWorkService service) {
            return new TestScheduler(execution, service);
        }

        @Bean
        TransactionalWorkService workService(Execution execution) {
            return new TransactionalWorkService(execution);
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource database) {
            return new DataSourceTransactionManager(database);
        }

        @Bean
        TestListener listener(TestScheduler scheduler) {
            return new TestListener(scheduler);
        }
    }

    /** Job minimal dont la durée ou l'erreur restent sous le contrôle du scénario. */
    static class TestScheduler {
        private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(TestScheduler.class);
        private final Execution execution;
        private final TransactionalWorkService service;

        TestScheduler(Execution execution, TransactionalWorkService service) {
            this.execution = execution;
            this.service = service;
        }

        @HealthcheckScheduler(JOB)
        @SchedulerLock(name = JOB, lockAtMostFor = "PT1M")
        @Scheduled(cron = Scheduled.CRON_DISABLED)
        public void run() {
            LOGGER.info("Début du scheduler {} [executionId={}]", JOB, SchedulerExecutionTrace.begin());
            try {
                if (TransactionSynchronizationManager.isActualTransactionActive()) {
                    throw new IllegalStateException("Le scheduler doit être exécuté hors transaction");
                }
                net.javacrumbs.shedlock.core.LockAssert.assertLocked();
                execution.transactionInScheduler = TransactionSynchronizationManager.isActualTransactionActive();
                service.run();
            } finally {
                LOGGER.info("Fin du scheduler {} [executionId={}]", JOB, SchedulerExecutionTrace.end());
            }
        }
    }

    /**
     * Le bean intermédiaire ouvre la transaction seulement après l'entrée du scheduler.
     * La transaction réelle permet de distinguer cette frontière d'une simple annotation décorative.
     */
    static class TransactionalWorkService {
        private final Execution execution;

        TransactionalWorkService(Execution execution) {
            this.execution = execution;
        }

        @Transactional
        public void run() {
            execution.transactionInService = TransactionSynchronizationManager.isActualTransactionActive();
            execution.calls.incrementAndGet();
            execution.entered.countDown();
            if (execution.block) {
                try {
                    if (!execution.release.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Le test n'a pas libéré le traitement");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Traitement de test interrompu", interrupted);
                }
            }
            if (execution.failure != null) {
                throw execution.failure;
            }
        }
    }

    /** La relance traverse le proxy injecté, exactement comme dans un listener applicatif. */
    static class TestListener {
        private final TestScheduler scheduler;

        TestListener(TestScheduler scheduler) {
            this.scheduler = scheduler;
        }

        @EventListener
        public void onHealthcheckEvent(HealthcheckEvent event) {
            if (JOB.equals(event.getEventName())) {
                scheduler.run();
            }
        }
    }

    static class Execution {
        final boolean block;
        final AtomicInteger calls = new AtomicInteger();
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        RuntimeException failure;
        boolean transactionInScheduler;
        boolean transactionInService;

        Execution(boolean block) {
            this.block = block;
        }
    }

    /** Capture uniquement les traces du point d'entrée et restaure le logger après chaque scénario. */
    static class SchedulerLogs implements AutoCloseable {
        private final Logger logger = (Logger) LoggerFactory.getLogger(TestScheduler.class);
        private final Level previousLevel = logger.getLevel();
        private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

        SchedulerLogs() {
            appender.start();
            logger.setLevel(Level.INFO);
            logger.addAppender(appender);
        }

        List<ILoggingEvent> events() {
            return appender.list;
        }

        @Override
        public void close() {
            logger.detachAppender(appender);
            logger.setLevel(previousLevel);
            appender.stop();
        }
    }
}
