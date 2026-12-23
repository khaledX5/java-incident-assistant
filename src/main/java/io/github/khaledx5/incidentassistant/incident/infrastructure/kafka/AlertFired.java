package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import java.time.Instant;

/** The message on {@link IncidentTopics#ALERTS}. Kept apart from the domain so each can change alone. */
record AlertFired(
        String fingerprint,
        String name,
        String service,
        String severity,
        String summary,
        String description,
        Instant startsAt) {

    static AlertFired from(Alert alert) {
        return new AlertFired(
                alert.fingerprint(),
                alert.name(),
                alert.service(),
                alert.severity(),
                alert.summary(),
                alert.description(),
                alert.startsAt());
    }

    /** @throws IllegalArgumentException when another producer sent something that is not a valid alert */
    Alert toAlert() {
        return new Alert(fingerprint, name, service, severity, summary, description, startsAt);
    }
}
