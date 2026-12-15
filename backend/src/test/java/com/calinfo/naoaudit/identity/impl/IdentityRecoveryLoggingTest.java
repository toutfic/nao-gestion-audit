package com.calinfo.naoaudit.identity.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import com.calinfo.naoaudit.common.PaginationFactory;
import com.calinfo.naoaudit.common.exception.ExceptionOriginResolver;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import com.calinfo.naoaudit.identity.IdentityProfileEntity;
import com.calinfo.naoaudit.identity.IdentityProfileReadRepository;
import com.calinfo.naoaudit.support.LogCapture;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Rejoue la collision d'unicité après une première connexion, indépendamment de l'ordonnancement du SGBD. */
class IdentityRecoveryLoggingTest {
    @Test
    void recoveredCollisionKeepsItsRedactedStackAtDebugAndItsMessageAtWarn() {
        var writes = mock(IdentityProfileWriteRepository.class);
        var transactions = mock(PlatformTransactionManager.class);
        var failedAttempt = new SimpleTransactionStatus();
        var retry = new SimpleTransactionStatus();
        when(transactions.getTransaction(any(TransactionDefinition.class))).thenReturn(failedAttempt, retry);
        var failure = new DataIntegrityViolationException("requete-interne-fictive",
                new SQLException("cle-privee-fictive", "23505"));
        doThrow(failure).when(writes).reserve("auditor", "auditor");
        var profile = new IdentityProfileEntity();
        when(writes.findByUsername("auditor")).thenReturn(Optional.of(profile));
        var service = new IdentityServiceImpl(mock(PaginationFactory.class), mock(IdentityProfileReadRepository.class),
                writes, mock(AccessChangeWriteRepository.class), transactions, new ExceptionReportRegistry());
        var token = OidcIdToken.withTokenValue("test-only").subject("subject-auditor")
                .claim("preferred_username", "auditor").claim("roles", List.of("AUDITOR")).build();

        try (var events = new LogCapture(IdentityServiceImpl.class)) {
            service.synchronise(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token));

            // La reprise n'est annoncée qu'après la liaison réussie dans une nouvelle transaction.
            var order = inOrder(transactions, writes);
            order.verify(transactions).rollback(failedAttempt);
            order.verify(writes).findByUsername("auditor");
            order.verify(transactions).commit(retry);
            assertThat(profile.getSubjectId()).isEqualTo("subject-auditor");
            // Les décisions nominales de liaison ont leurs propres DEBUG sans pile. Seul le
            // traitement de l'exception émet le couple DEBUG (pile) puis WARN (message seul).
            var recovery = events.list.stream().filter(event -> event.getThrowableProxy() != null
                    || event.getLevel().isGreaterOrEqual(Level.WARN)).toList();
            assertThat(recovery).extracting(ILoggingEvent::getLevel).containsExactly(Level.DEBUG, Level.WARN);
            var debug = recovery.get(0);
            var warn = recovery.get(1);
            assertThat(debug.getLoggerName()).isEqualTo(IdentityServiceImpl.class.getName());
            assertThat(debug.getFormattedMessage()).contains("[exceptionOrigin=" + ExceptionOriginResolver.resolve(failure) + "]");
            assertThat(debug.getThrowableProxy().getCause()).isNotNull();
            assertThat(debug.getFormattedMessage() + ThrowableProxyUtil.asString(debug.getThrowableProxy()))
                    .doesNotContain("requete-interne-fictive", "cle-privee-fictive");
            assertThat(warn.getFormattedMessage()).isEqualTo(debug.getFormattedMessage());
            assertThat(warn.getThrowableProxy()).isNull();
        }
    }
}
