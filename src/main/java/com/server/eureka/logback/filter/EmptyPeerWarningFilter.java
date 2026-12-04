package com.server.eureka.logback.filter;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.spi.FilterReply;
import org.slf4j.Marker;

public class EmptyPeerWarningFilter extends TurboFilter {
    private static final String LOGGER = "com.netflix.eureka.cluster.PeerEurekaNodes";
    private static final String MESSAGE = "The replica size seems to be empty. Check the route 53 DNS Registry";

    private boolean enabled;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public FilterReply decide(Marker marker, Logger logger, Level level, String format, Object[] arguments,
                              Throwable failure) {
        if (isStarted() && enabled && level == Level.WARN && failure == null
                && LOGGER.equals(logger.getName()) && MESSAGE.equals(format)) {
            return FilterReply.DENY;
        }
        return FilterReply.NEUTRAL;
    }
}
