package com.calinfo.naoaudit.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import com.calinfo.naoaudit.common.exception.BusinessException;
import com.calinfo.naoaudit.common.exception.ExceptionOriginResolver;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import com.calinfo.naoaudit.common.exception.TechnicalException;
import com.calinfo.naoaudit.common.exception.impl.GlobalExceptionHandler;
import com.calinfo.naoaudit.support.LogCapture;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Observe les événements tels que les reçoit Logback, avant leur mise en forme pour la console. */
class ExceptionLoggingTest {
    private final ExceptionReportRegistry reports = new ExceptionReportRegistry();
    private final GlobalExceptionHandler http = new GlobalExceptionHandler(reports);

    /** Deux rejets passés par le même advice doivent rester distinguables par leur lieu de construction. */
    @Test
    void commonHandlerKeepsEachOriginAndOnlyReportsAnEscalatedCauseOnce() {
        var first = DomainFixture.rejection();
        var second = new BusinessException("test.other");
        var escalation = new TechnicalException("Diagnostic de test", first);
        try (var events = new LogCapture(GlobalExceptionHandler.class)) {
            http.handleBusiness(first);
            http.handleBusiness(second);
            http.handleTechnical(escalation);
            http.handleTechnical(new TechnicalException("Autre enveloppe", first));
            http.handleBusiness(first);

            assertThat(events.list).extracting(ILoggingEvent::getLevel)
                    .containsExactly(Level.DEBUG, Level.DEBUG, Level.ERROR);
            assertEvent(events.list.get(0), DomainFixture.class, first);
            assertEvent(events.list.get(1), ExceptionLoggingTest.class, second);
            assertEvent(events.list.get(2), ExceptionLoggingTest.class, escalation);
        }
        second.setStackTrace(new StackTraceElement[0]);
        assertThat(ExceptionOriginResolver.resolve(second)).isEqualTo("unknown");
    }

    /** La trace de sécurité conserve l'origine et les causes sans recopier les valeurs sensibles de la requête. */
    @Test
    void securityFilterEmitsItsOwnSanitisedDiagnosticAndPublicResponse() throws Exception {
        var filter = new SessionFailureHandler(JsonMapper.builder().build(), reports);
        var denial = new AccessDeniedException("valeur-csrf-fictive", new RuntimeException("detail-prive-fictif"));
        var response = new MockHttpServletResponse();
        // MVC rend l'exception originale à la sécurité. Sa trace de routage ne doit pas recopier la pile sensible.
        try (var routing = new LogCapture(GlobalExceptionHandler.class);
             var events = new LogCapture(SessionFailureHandler.class)) {
            assertThatThrownBy(() -> http.handleUnexpected(denial)).isSameAs(denial);
            assertThat(routing.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
                assertThat(event.getFormattedMessage()).contains("filtre de sécurité").doesNotContain("valeur-csrf-fictive");
                assertThat(event.getThrowableProxy()).isNull();
            });
            filter.handle(new MockHttpServletRequest(), response, denial);
            assertThat(events.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
                assertThat(event.getLoggerName()).isEqualTo(SessionFailureHandler.class.getName());
                assertThat(event.getFormattedMessage()).contains("[exceptionOrigin=" + getClass().getName() + "]");
                assertThat(event.getThrowableProxy().getCause()).isNotNull();
                assertThat(event.getFormattedMessage() + ThrowableProxyUtil.asString(event.getThrowableProxy()))
                        .doesNotContain("valeur-csrf-fictive", "detail-prive-fictif");
            });
        }
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("identity.forbidden")
                .doesNotContain("exceptionOrigin", "valeur-csrf-fictive", "detail-prive-fictif");
    }

    /** Plusieurs frontières peuvent recevoir simultanément des enveloppes différentes de la même cause. */
    @Test
    void onlyOneConcurrentBoundaryCanReserveTheError() throws Exception {
        var cause = new RuntimeException("incident");
        var simultaneous = new CyclicBarrier(8);
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Boolean>> claims = new ArrayList<>();
            for (int i = 0; i < simultaneous.getParties(); i++) {
                claims.add(workers.submit(() -> {
                    simultaneous.await(10, TimeUnit.SECONDS);
                    return reports.claimFailure(new RuntimeException(cause));
                }));
            }
            int accepted = 0;
            for (var claim : claims) {
                if (claim.get(10, TimeUnit.SECONDS)) accepted++;
            }
            assertThat(accepted).isOne();
        }
        assertThat(reports.isUnreported(cause)).isFalse();
        assertThat(reports.claimFailure(new RuntimeException("incident"))).isTrue();
    }

    private static void assertEvent(ILoggingEvent event, Class<?> origin, Throwable failure) {
        assertThat(event.getLoggerName()).isEqualTo(GlobalExceptionHandler.class.getName());
        assertThat(event.getFormattedMessage()).contains("[exceptionOrigin=" + origin.getName() + "]");
        assertThat(((ThrowableProxy) event.getThrowableProxy()).getThrowable()).isSameAs(failure);
    }

    /** Le premier rejet et le second naissent dans des classes distinctes, comme dans deux domaines métier. */
    private static class DomainFixture {
        static BusinessException rejection() {
            return new BusinessException("test.rejected");
        }
    }

}
