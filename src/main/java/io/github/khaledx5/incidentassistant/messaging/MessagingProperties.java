package io.github.khaledx5.incidentassistant.messaging;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Kafka settings every module shares.
 *
 * @param sendTimeout how long to wait for the broker to confirm a message
 * @param topics size of the declared topics
 * @param retry how every listener treats a message it cannot handle
 */
@ConfigurationProperties("messaging")
public record MessagingProperties(
        @DefaultValue("5s") Duration sendTimeout,
        @DefaultValue Topics topics,
        @DefaultValue Retry retry) {

    /**
     * @param partitions partitions of each declared topic
     * @param replicas replicas of each declared topic; one is enough for a single local broker
     */
    public record Topics(
            @DefaultValue("3") int partitions,
            @DefaultValue("1") short replicas) {}

    /**
     * @param attempts total tries per message, the first one included
     * @param delay wait before the first retry
     * @param multiplier how much longer each further retry waits
     * @param maxDelay longest wait between two tries
     */
    public record Retry(
            @DefaultValue("4") int attempts,
            @DefaultValue("1s") Duration delay,
            @DefaultValue("3") double multiplier,
            @DefaultValue("30s") Duration maxDelay) {

        public Retry {
            if (attempts < 1) {
                throw new IllegalArgumentException("messaging.retry.attempts must be at least 1");
            }
        }
    }
}
