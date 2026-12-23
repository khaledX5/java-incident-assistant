package io.github.khaledx5.incidentassistant.messaging;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** How every Kafka listener of the application treats a message it cannot handle. */
@ConfigurationProperties("messaging")
record MessagingProperties(@DefaultValue Retry retry) {

    /**
     * @param attempts total tries per message, the first one included
     * @param delay wait before the first retry
     * @param multiplier how much longer each further retry waits
     * @param maxDelay longest wait between two tries
     */
    record Retry(
            @DefaultValue("4") int attempts,
            @DefaultValue("1s") Duration delay,
            @DefaultValue("3") double multiplier,
            @DefaultValue("30s") Duration maxDelay) {

        Retry {
            if (attempts < 1) {
                throw new IllegalArgumentException("messaging.retry.attempts must be at least 1");
            }
        }
    }
}
