package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.EvidenceGate;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Turns alerts into incidents and looks for an explanation.
 *
 * <p>An incident that already has a result is left alone. One without, because an earlier try failed, is
 * picked up again by the next repeat of its alert.
 */
@Service
public class AlertHandler {

    private static final Logger log = LoggerFactory.getLogger(AlertHandler.class);

    private final IncidentStore incidents;
    private final EvidenceSearch evidenceSearch;
    private final EvidenceGate gate;

    AlertHandler(IncidentStore incidents, EvidenceSearch evidenceSearch, EvidenceGate gate) {
        this.incidents = incidents;
        this.evidenceSearch = evidenceSearch;
        this.gate = gate;
    }

    public void handle(Alert alert) {
        Incident incident = incidents.open(alert);
        if (incident.status() != IncidentStatus.PENDING) {
            return;
        }
        List<Evidence> evidence = evidenceSearch.findFor(alert);
        if (!gate.isEnough(evidence)) {
            incidents.conclude(incident.id(), IncidentStatus.NOT_ENOUGH_EVIDENCE);
            log.info("Not enough evidence to diagnose incident {}", incident.id());
        }
    }
}
