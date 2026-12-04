package com.server.eureka.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.netflix.eureka.EurekaServerContext;
import com.netflix.eureka.registry.PeerAwareInstanceRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SelfPreservationConfigTest {
    @Test
    void logsProtectionTransitionsAndExportsActualLeaseExpirationStatus() {
        var context = mock(EurekaServerContext.class);
        var registry = mock(PeerAwareInstanceRegistry.class);
        when(context.getRegistry()).thenReturn(registry);
        when(registry.isSelfPreservationModeEnabled()).thenReturn(true);
        when(registry.isLeaseExpirationEnabled()).thenReturn(true);

        var logger = (Logger) LoggerFactory.getLogger(SelfPreservationConfig.class);
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        var meters = new SimpleMeterRegistry();
        try {
            var config = new SelfPreservationConfig(context, meters);
            config.initSelfPreservationMetrics();
            var leaseExpiration = meters.get("eureka.server.lease.expiration.enabled").gauge();

            config.logSelfPreservationStatus();
            assertThat(leaseExpiration.value()).isEqualTo(1);

            when(registry.isLeaseExpirationEnabled()).thenReturn(false);
            config.logSelfPreservationStatus();
            config.logSelfPreservationStatus();
            assertThat(leaseExpiration.value()).isZero();
            assertThat(events.list).filteredOn(event -> event.getLevel() == Level.WARN)
                    .singleElement().extracting(ILoggingEvent::getFormattedMessage)
                    .asString().contains("Eureka lease expiration paused");

            when(registry.isLeaseExpirationEnabled()).thenReturn(true);
            config.logSelfPreservationStatus();
            assertThat(leaseExpiration.value()).isEqualTo(1);
            assertThat(events.list).anyMatch(event -> event.getFormattedMessage().contains("Eureka lease expiration resumed"));
        } finally {
            meters.close();
            logger.detachAppender(events);
            events.stop();
        }
    }
}
