package io.github.khaledx5.incidentassistant.incident.application;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AlertHandlerTest {

    private static final Alert ALERT = Alerts.firing("f1");
    private static final UUID ID = UUID.randomUUID();

    private final IncidentStore incidents = mock();
    private final Diagnostician diagnostician = mock();
    private final AlertHandler handler = new AlertHandler(incidents, diagnostician);

    @Test
    void recordsHowTheDiagnosisEnded() {
        givenIncident(null);
        given(diagnostician.diagnose(ALERT)).willReturn(Conclusion.notEnoughEvidence());

        handler.handle(ALERT);

        verify(incidents).conclude(ID, Conclusion.notEnoughEvidence());
    }

    @Test
    void leavesAnIncidentWithAResultAlone() {
        givenIncident(Conclusion.answerRejected());

        handler.handle(ALERT);

        verifyNoInteractions(diagnostician);
        verify(incidents, never()).conclude(any(), any());
    }

    @Test
    void leavesTheIncidentPendingWhenTheDiagnosisFails() {
        givenIncident(null);
        given(diagnostician.diagnose(ALERT)).willThrow(new IllegalStateException("model is down"));

        assertThatIllegalStateException().isThrownBy(() -> handler.handle(ALERT));

        verify(incidents, never()).conclude(any(), any());
    }

    private void givenIncident(Conclusion conclusion) {
        given(incidents.open(ALERT)).willReturn(new Incident(ID, ALERT, conclusion, Alerts.NOON));
    }
}
