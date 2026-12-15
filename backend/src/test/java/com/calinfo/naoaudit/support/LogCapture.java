package com.calinfo.naoaudit.support;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

/** Isole les événements de la classe testée. La fermeture restaure le niveau et la propagation d'origine. */
public final class LogCapture extends ListAppender<ILoggingEvent> implements AutoCloseable {
    private final Logger category;
    private final Level originalLevel;
    private final boolean originalAdditive;

    public LogCapture(Class<?> source) {
        this(source, Level.DEBUG);
    }

    /** Un niveau explicite permet d'exercer la même décision avec et sans diagnostic. */
    public LogCapture(Class<?> source, Level level) {
        var logging = (LoggerContext) LoggerFactory.getILoggerFactory();
        category = logging.getLogger(source);
        originalLevel = category.getLevel();
        originalAdditive = category.isAdditive();
        setContext(logging);
        start();
        category.addAppender(this);
        category.setAdditive(false);
        category.setLevel(level);
    }

    @Override
    public void close() {
        category.detachAppender(this);
        category.setLevel(originalLevel);
        category.setAdditive(originalAdditive);
        stop();
    }
}
