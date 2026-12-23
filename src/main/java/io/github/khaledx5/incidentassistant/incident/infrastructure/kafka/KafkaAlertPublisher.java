package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.incident.application.AlertNotQueuedException;
import io.github.khaledx5.incidentassistant.incident.application.AlertPublisher;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.messaging.ConfirmedSender;
import io.github.khaledx5.incidentassistant.messaging.MessageNotSentException;
import org.springframework.stereotype.Component;

/**
 * Kafka adapter for {@link AlertPublisher}.
 *
 * <p>The fingerprint is the key, so repeats of one alert land on one partition and are never handled at
 * the same time.
 */
@Component
class KafkaAlertPublisher implements AlertPublisher {

    private final ConfirmedSender sender;

    KafkaAlertPublisher(ConfirmedSender sender) {
        this.sender = sender;
    }

    @Override
    public void publish(Alert alert) {
        try {
            sender.send(IncidentTopics.ALERTS, alert.fingerprint(), AlertFired.from(alert));
        } catch (MessageNotSentException ex) {
            throw new AlertNotQueuedException(alert.fingerprint(), ex);
        }
    }
}
