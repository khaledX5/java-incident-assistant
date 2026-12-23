package io.github.khaledx5.incidentassistant.incident.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One occurrence of a problem, no matter how often its alert is repeated.
 *
 * @param receivedAt when the first alert about it arrived
 */
public record Incident(UUID id, Alert alert, IncidentStatus status, Instant receivedAt) {}
