package io.github.khaledx5.incidentassistant.incident.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.EvidenceGate;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AlertHandlerTest {

    private static final Alert ALERT = Alerts.firing("f1");
    private static final UUID ID = UUID.randomUUID();

    private final IncidentStore incidents = mock();
    private final EvidenceSearch evidenceSearch = mock();
    private final AlertHandler handler = new AlertHandler(incidents, evidenceSearch, new EvidenceGate(0.45));

    @Test
    void refusesToDiagnoseOnWeakEvidence() {
        givenIncident(IncidentStatus.PENDING);
        given(evidenceSearch.findFor(ALERT)).willReturn(List.of(evidence(0.3)));

        handler.handle(ALERT);

        verify(incidents).conclude(ID, IncidentStatus.NOT_ENOUGH_EVIDENCE);
    }

    @Test
    void doesNotRefuseOnGoodEvidence() {
        givenIncident(IncidentStatus.PENDING);
        given(evidenceSearch.findFor(ALERT)).willReturn(List.of(evidence(0.8)));

        handler.handle(ALERT);

        verify(incidents, never()).conclude(any(), any());
    }

    @Test
    void leavesAnIncidentWithAResultAlone() {
        givenIncident(IncidentStatus.NOT_ENOUGH_EVIDENCE);

        handler.handle(ALERT);

        verifyNoInteractions(evidenceSearch);
        verify(incidents, never()).conclude(any(), any());
    }

    private void givenIncident(IncidentStatus status) {
        given(incidents.open(ALERT)).willReturn(new Incident(ID, ALERT, status, Alerts.NOON));
    }

    private static Evidence evidence(double similarity) {
        return new Evidence("kafka-lag", "Kafka lag", "Fix", "Add consumers.", similarity);
    }
}
