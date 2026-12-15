package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Vérifie les événements réellement envoyés à Logback, plutôt que la présence
 * d'un appel de méthode : WARN ne doit pas embarquer de throwable et DEBUG ne
 * doit révéler aucun message HTTP/SQL, même dans les causes et suppressed.
 */
@Slf4j
class HealthcheckExceptionLogUtilsTest {

    // Seule la capture des événements nécessite l'accès à Logback.
    private final Logger capture = (Logger) log;
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Level previousLevel;
    private boolean previousAdditive;

    @BeforeEach
    void observeLesEvenementsSansLesEnvoyerALaConsole() {
        previousLevel = capture.getLevel();
        previousAdditive = capture.isAdditive();
        capture.setLevel(Level.DEBUG);
        capture.setAdditive(false);
        appender.start();
        capture.addAppender(appender);
    }

    @AfterEach
    void restaureLeLoggerPartageAvecLesAutresTests() {
        capture.detachAppender(appender);
        appender.stop();
        capture.setLevel(previousLevel);
        capture.setAdditive(previousAdditive);
    }

    @Test
    void uneRepriseTraceLaStructureEnDebugEtUnWarningSansStackTrace() {
        IOException failure = new IOException("URL https://monitor.invalid/ping/secret-factice");
        failure.initCause(new IllegalStateException("X-Api-Key: cle-factice-cachee"));
        failure.addSuppressed(new IllegalArgumentException("corps-sql-factice-cache"));
        StackTraceElement frame = new StackTraceElement("com.calinfo.test.Worker", "execute", "Worker.java", 42);
        failure.setStackTrace(new StackTraceElement[]{frame});

        HealthcheckExceptionLogUtils.recovered(log, "Supervision différée", failure);

        assertThat(appender.list).hasSize(2);
        ILoggingEvent debug = appender.list.get(0);
        ILoggingEvent warning = appender.list.get(1);
        assertThat(debug.getLevel()).isEqualTo(Level.DEBUG);
        assertThat(debug.getThrowableProxy()).isNotNull();
        String diagnostic = ThrowableProxyUtil.asString(debug.getThrowableProxy());
        assertThat(diagnostic).contains(IOException.class.getName(), IllegalStateException.class.getName(),
                        IllegalArgumentException.class.getName(), "Worker.java:42")
                .doesNotContain("monitor.invalid", "secret-factice", "cle-factice-cachee",
                        "corps-sql-factice-cache", "X-Api-Key");
        assertThat(warning.getLevel()).isEqualTo(Level.WARN);
        assertThat(warning.getFormattedMessage()).isEqualTo("Supervision différée");
        assertThat(warning.getThrowableProxy()).isNull();
    }

    @Test
    void unePriseEnChargeNormaleNeProduitQueLeDiagnosticDebug() {
        HealthcheckExceptionLogUtils.handled(log, "Identité rejetée", new IllegalArgumentException("entrée-factice"));

        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.get(0).getLevel()).isEqualTo(Level.DEBUG);
        assertThat(ThrowableProxyUtil.asString(appender.list.get(0).getThrowableProxy()))
                .contains(IllegalArgumentException.class.getName()).doesNotContain("entrée-factice");
    }

    @Test
    void leDiagnosticNeModifieNiLesMessagesNiLesReferencesOriginales() {
        IOException cause = new IOException("cause-factice");
        IllegalStateException original = new IllegalStateException("message-factice", cause);
        Throwable suppressed = new IllegalArgumentException("suppressed-factice");
        original.addSuppressed(suppressed);
        List<StackTraceElement> initialFrames = List.of(original.getStackTrace());

        RuntimeException diagnostic = HealthcheckExceptionLogUtils.diagnostic(original);

        assertThat(original.getMessage()).isEqualTo("message-factice");
        assertThat(original.getCause()).isSameAs(cause);
        assertThat(original.getSuppressed()).containsExactly(suppressed);
        assertThat(original.getStackTrace()).containsExactlyElementsOf(initialFrames);
        assertThat(diagnostic).isNotSameAs(original);
        assertThat(diagnostic.getCause()).isNotSameAs(cause);
        assertThat(diagnostic.getSuppressed()[0]).isNotSameAs(suppressed);
    }

    @Test
    void lesCyclesEtReferencesPartageesRestentJournalisablesSansMessageBrut() {
        IllegalStateException first = new IllegalStateException("premier-secret-factice");
        IllegalArgumentException second = new IllegalArgumentException("second-secret-factice");
        first.initCause(second);
        second.initCause(first);
        first.addSuppressed(second);

        RuntimeException diagnostic = HealthcheckExceptionLogUtils.diagnostic(first);
        assertThat(diagnostic.getCause().getCause()).isSameAs(diagnostic);
        assertThat(diagnostic.getSuppressed()[0]).isSameAs(diagnostic.getCause());

        HealthcheckExceptionLogUtils.recovered(log, "Cycle différé", first);
        assertThat(ThrowableProxyUtil.asString(appender.list.get(0).getThrowableProxy()))
                .contains(IllegalStateException.class.getName(), IllegalArgumentException.class.getName())
                .doesNotContain("premier-secret-factice", "second-secret-factice");
    }

    @Test
    void uneExceptionAbsenteProduitUnDiagnosticSansFrames() {
        RuntimeException diagnostic = HealthcheckExceptionLogUtils.diagnostic(null);
        assertThat(diagnostic.getStackTrace()).isEmpty();
        assertThat(diagnostic.getCause()).isNull();

        HealthcheckExceptionLogUtils.handled(log, "Diagnostic absent", null);
        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.get(0).getThrowableProxy()).isNotNull();
    }
}
