package io.github.khaledx5.incidentassistant.incident.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One occurrence of a problem, no matter how often its alert is repeated.
 *
 * @param conclusion null for as long as there is no result
 * @param receivedAt when the first alert about it arrived
 */
public record Incident(UUID id, Alert alert, Conclusion conclusion, Instant receivedAt) {

    public IncidentStatus status() {
        return conclusion == null ? IncidentStatus.PENDING : conclusion.status();
    }
}
