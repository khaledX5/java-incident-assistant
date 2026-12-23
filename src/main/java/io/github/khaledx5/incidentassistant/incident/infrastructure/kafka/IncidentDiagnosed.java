package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * The message on {@link IncidentTopics#DIAGNOSED}.
 *
 * @param incidentId also tells a repeated message apart from a new one
 * @param diagnosis null unless the status is {@link IncidentStatus#DIAGNOSED}
 */
record IncidentDiagnosed(
        UUID incidentId,
        String alertName,
        String service,
        String severity,
        Instant startsAt,
        IncidentStatus status,
        Diagnosis diagnosis) {

    static IncidentDiagnosed of(Incident incident, Conclusion conclusion) {
        return new IncidentDiagnosed(
                incident.id(),
                incident.alert().name(),
                incident.alert().service(),
                incident.alert().severity(),
                incident.alert().startsAt(),
                conclusion.status(),
                conclusion.diagnosis());
    }
}
