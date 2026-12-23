package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.incident.application.AlertHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Handles queued alerts. Kafka may deliver one more than once, which the handler treats as a repeat. */
@Component
class AlertFiredListener {

    private final AlertHandler handler;

    AlertFiredListener(AlertHandler handler) {
        this.handler = handler;
    }

    /**
     * The message type comes from this setting, never from a class name sent by the producer.
     *
     * <p>Alerts are fetched one by one. A diagnosis can take a minute, and Kafka takes the partitions away
     * from a consumer that needs more than five minutes for everything it fetched.
     */
    @KafkaListener(
            topics = IncidentTopics.ALERTS,
            properties = {
                "max.poll.records=1",
                "spring.json.value.default.type=io.github.khaledx5.incidentassistant.incident.infrastructure.kafka.AlertFired"
            })
    void onFired(AlertFired message) {
        handler.handle(message.toAlert());
    }
}
