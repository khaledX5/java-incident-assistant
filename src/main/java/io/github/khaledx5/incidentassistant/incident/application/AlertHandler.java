package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Turns alerts into incidents. Handling the same alert again changes nothing. */
@Service
public class AlertHandler {

    private static final Logger log = LoggerFactory.getLogger(AlertHandler.class);

    private final IncidentStore incidents;

    AlertHandler(IncidentStore incidents) {
        this.incidents = incidents;
    }

    public void handle(Alert alert) {
        Incident incident = incidents.open(alert);
        log.info("Alert {} belongs to incident {}", alert.fingerprint(), incident.id());
    }
}
