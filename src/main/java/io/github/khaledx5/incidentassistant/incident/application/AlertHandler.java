package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Turns alerts into incidents and has them diagnosed and announced.
 *
 * <p>An incident that already has a result is left alone. One without, because an earlier try failed, is
 * picked up again by the next repeat of its alert.
 */
@Service
public class AlertHandler {

    private static final Logger log = LoggerFactory.getLogger(AlertHandler.class);

    private final IncidentStore incidents;
    private final Diagnostician diagnostician;
    private final IncidentAnnouncer announcer;

    AlertHandler(IncidentStore incidents, Diagnostician diagnostician, IncidentAnnouncer announcer) {
        this.incidents = incidents;
        this.diagnostician = diagnostician;
        this.announcer = announcer;
    }

    /**
     * Every step is stored before the next one starts. When one fails, the alert is delivered again and
     * continues there, so a finished diagnosis is never paid for twice.
     */
    public void handle(Alert alert) {
        Incident opened = incidents.open(alert);
        Incident incident = opened.conclusion() == null ? diagnose(opened) : opened;
        if (!incident.announced()) {
            announcer.announce(incident, incident.conclusion());
            incidents.markAnnounced(incident.id());
        }
    }

    private Incident diagnose(Incident incident) {
        // Outside any transaction: a model can take a minute, too long to hold a database connection.
        Conclusion conclusion = diagnostician.diagnose(incident.alert());
        Incident concluded = incidents.conclude(incident.id(), conclusion);
        log.info("Incident {} is now {}", concluded.id(), concluded.status());
        return concluded;
    }
}
