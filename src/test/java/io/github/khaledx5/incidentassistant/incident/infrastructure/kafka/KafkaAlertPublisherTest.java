package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.khaledx5.incidentassistant.incident.application.AlertNotQueuedException;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.messaging.ConfirmedSender;
import io.github.khaledx5.incidentassistant.messaging.MessageNotSentException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class KafkaAlertPublisherTest {

    private static final Alert ALERT = new Alert(
            "f1",
            "LagHigh",
            "orders",
            "critical",
            "Orders are late",
            "Lag is 50000",
            Instant.parse("2026-12-24T12:00:00Z"));

    private final ConfirmedSender sender = mock();
    private final KafkaAlertPublisher publisher = new KafkaAlertPublisher(sender);

    @Test
    void sendsTheAlertKeyedByItsFingerprint() {
        publisher.publish(ALERT);

        verify(sender).send("alerts.fired", "f1", AlertFired.from(ALERT));
    }

    @Test
    void reportsAnAlertTheBrokerDidNotConfirm() {
        willThrow(new MessageNotSentException("alerts.fired", "f1", null))
                .given(sender)
                .send("alerts.fired", "f1", AlertFired.from(ALERT));

        assertThatExceptionOfType(AlertNotQueuedException.class).isThrownBy(() -> publisher.publish(ALERT));
    }
}
