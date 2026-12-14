package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Simule l'insertion concurrente entre la lecture et l'écriture. Le diagnostic
 * de reprise n'est légitime qu'après confirmation du même couple dans le registre ;
 * le conflit non récupéré reste à la charge de sa frontière centrale extérieure.
 */
class HealthcheckRecoveryLoggingTest {

    private static final String EXPECTED_UUID = "50f54006-758b-4b69-bf0b-098b112364d2";
    private static final String OTHER_UUID = "eccbc926-ee2b-43fc-8d57-42128570d345";
    private final Logger logger = (Logger) LoggerFactory.getLogger(JdbcHealthcheckService.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Level previousLevel;
    private boolean previousAdditive;

    @BeforeEach
    void observeUniquementLeLoggerDuRegistre() {
        previousLevel = logger.getLevel();
        previousAdditive = logger.isAdditive();
        logger.setLevel(Level.DEBUG);
        logger.setAdditive(false);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void restaureLeLoggerDuRegistre() {
        logger.detachAppender(appender);
        appender.stop();
        logger.setLevel(previousLevel);
        logger.setAdditive(previousAdditive);
    }

    @Test
    void unDoublonReutilisableTraceLaRepriseSansRevelerLeMessageSql() {
        registryWithConcurrentMapping(EXPECTED_UUID).setNameAndUuidMapping("EXPORT", EXPECTED_UUID);

        assertThat(appender.list).hasSize(2);
        assertThat(appender.list.get(0).getLevel()).isEqualTo(Level.DEBUG);
        assertThat(ThrowableProxyUtil.asString(appender.list.get(0).getThrowableProxy()))
                .contains(DuplicateKeyException.class.getName()).doesNotContain("parametre-sql-factice-cache");
        assertThat(appender.list.get(1).getLevel()).isEqualTo(Level.WARN);
        assertThat(appender.list.get(1).getThrowableProxy()).isNull();
    }

    @Test
    void unConflitNonRecupereNeJournalisePasUneFausseReprise() {
        assertThatThrownBy(() -> registryWithConcurrentMapping(OTHER_UUID)
                .setNameAndUuidMapping("EXPORT", EXPECTED_UUID))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(RuntimeException.class);

        assertThat(appender.list).isEmpty();
    }

    private static JdbcHealthcheckService registryWithConcurrentMapping(String concurrentUuid) {
        JdbcTemplate racingWriter = new JdbcTemplate() {
            @Override
            public int update(String sql, Object... arguments) {
                throw new DuplicateKeyException("parametre-sql-factice-cache");
            }
        };
        AtomicBoolean firstRead = new AtomicBoolean(true);
        return new JdbcHealthcheckService(racingWriter, new HealthcheckProperties()) {
            @Override
            public Optional<String> getUuidFromName(String name) {
                return firstRead.getAndSet(false) ? Optional.empty() : Optional.of(concurrentUuid);
            }
        };
    }
}
