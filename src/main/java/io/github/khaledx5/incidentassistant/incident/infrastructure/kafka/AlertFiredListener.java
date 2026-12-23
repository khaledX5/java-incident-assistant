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

    /** The message type comes from this setting, never from a class name sent by the producer. */
    @KafkaListener(
            topics = IncidentTopics.ALERTS,
            properties =
                    "spring.json.value.default.type=io.github.khaledx5.incidentassistant.incident.infrastructure.kafka.AlertFired")
    void onFired(AlertFired message) {
        handler.handle(message.toAlert());
    }
}
