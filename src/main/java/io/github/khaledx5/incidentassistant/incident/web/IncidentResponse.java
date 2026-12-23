package io.github.khaledx5.incidentassistant.incident.web;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import java.time.Instant;
import java.util.UUID;

/** @param diagnosis null unless the status is {@link IncidentStatus#DIAGNOSED} */
record IncidentResponse(UUID id, IncidentStatus status, Alert alert, Diagnosis diagnosis, Instant receivedAt) {

    static IncidentResponse of(Incident incident) {
        return new IncidentResponse(
                incident.id(),
                incident.status(),
                incident.alert(),
                incident.conclusion() == null ? null : incident.conclusion().diagnosis(),
                incident.receivedAt());
    }
}
