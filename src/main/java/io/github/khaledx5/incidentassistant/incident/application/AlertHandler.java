package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Turns alerts into incidents and has them diagnosed.
 *
 * <p>An incident that already has a result is left alone. One without, because an earlier try failed, is
 * picked up again by the next repeat of its alert.
 */
@Service
public class AlertHandler {

    private static final Logger log = LoggerFactory.getLogger(AlertHandler.class);

    private final IncidentStore incidents;
    private final Diagnostician diagnostician;

    AlertHandler(IncidentStore incidents, Diagnostician diagnostician) {
        this.incidents = incidents;
        this.diagnostician = diagnostician;
    }

    public void handle(Alert alert) {
        Incident incident = incidents.open(alert);
        if (incident.status() != IncidentStatus.PENDING) {
            return;
        }
        // Outside any transaction: a model can take a minute, too long to hold a database connection.
        Conclusion conclusion = diagnostician.diagnose(alert);
        incidents.conclude(incident.id(), conclusion);
        log.info("Incident {} is now {}", incident.id(), conclusion.status());
    }
}
