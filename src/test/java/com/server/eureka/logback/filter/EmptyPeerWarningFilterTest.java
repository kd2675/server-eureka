package com.server.eureka.logback.filter;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class EmptyPeerWarningFilterTest {
    private static final String PEER_LOGGER = "com.netflix.eureka.cluster.PeerEurekaNodes";
    private static final String REPEATED_WARNING = "The replica size seems to be empty. Check the route 53 DNS Registry";

    @Test
    void suppressesOnlyTheExactWarning() {
        LoggerContext context = new LoggerContext();
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(events);
        EmptyPeerWarningFilter filter = new EmptyPeerWarningFilter();
        filter.setContext(context);
        filter.setEnabled(true);
        filter.start();
        context.addTurboFilter(filter);

        try {
            Logger peer = context.getLogger(PEER_LOGGER);
            peer.warn(REPEATED_WARNING);
            peer.warn("Replication update failed");
            peer.warn(REPEATED_WARNING, new IllegalStateException("peer failure"));
            peer.error(REPEATED_WARNING);
            context.getLogger("other.eureka.logger").warn(REPEATED_WARNING);
            filter.setEnabled(false);
            peer.warn(REPEATED_WARNING);

            assertThat(events.list)
                    .extracting(ILoggingEvent::getLevel, ILoggingEvent::getLoggerName, ILoggingEvent::getFormattedMessage)
                    .containsExactly(
                            tuple(Level.WARN, PEER_LOGGER, "Replication update failed"),
                            tuple(Level.WARN, PEER_LOGGER, REPEATED_WARNING),
                            tuple(Level.ERROR, PEER_LOGGER, REPEATED_WARNING),
                            tuple(Level.WARN, "other.eureka.logger", REPEATED_WARNING),
                            tuple(Level.WARN, PEER_LOGGER, REPEATED_WARNING));
            assertThat(events.list.get(1).getThrowableProxy()).isNotNull();
        } finally {
            context.stop();
        }
    }
}
