package io.github.khaledx5.incidentassistant.incident.application;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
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
import org.mockito.InOrder;

class AlertHandlerTest {

    private static final Alert ALERT = Alerts.firing("f1");
    private static final Conclusion RESULT = Conclusion.notEnoughEvidence();
    private static final UUID ID = UUID.randomUUID();

    private final IncidentStore incidents = mock();
    private final Diagnostician diagnostician = mock();
    private final IncidentAnnouncer announcer = mock();
    private final AlertHandler handler = new AlertHandler(incidents, diagnostician, announcer);

    @Test
    void storesTheResultBeforeItIsAnnounced() {
        Incident incident = givenIncident(null, false);
        given(diagnostician.diagnose(ALERT)).willReturn(RESULT);

        handler.handle(ALERT);

        InOrder inOrder = inOrder(incidents, announcer);
        inOrder.verify(incidents).conclude(ID, RESULT);
        inOrder.verify(announcer).announce(incident, RESULT);
        inOrder.verify(incidents).markAnnounced(ID);
    }

    @Test
    void leavesAnAnnouncedIncidentAlone() {
        givenIncident(RESULT, true);

        handler.handle(ALERT);

        verifyNoInteractions(diagnostician, announcer);
        verify(incidents, never()).conclude(any(), any());
    }

    @Test
    void announcesAStoredResultWithoutAskingTheModelAgain() {
        Incident incident = givenIncident(RESULT, false);

        handler.handle(ALERT);

        verifyNoInteractions(diagnostician);
        verify(announcer).announce(incident, RESULT);
        verify(incidents).markAnnounced(ID);
    }

    @Test
    void triesTheAnnouncementAgainWhenItFailed() {
        Incident incident = givenIncident(RESULT, false);
        willThrow(new IllegalStateException("broker is down")).given(announcer).announce(incident, RESULT);

        assertThatIllegalStateException().isThrownBy(() -> handler.handle(ALERT));

        verify(incidents, never()).markAnnounced(ID);
    }

    @Test
    void leavesTheIncidentPendingWhenTheDiagnosisFails() {
        givenIncident(null, false);
        given(diagnostician.diagnose(ALERT)).willThrow(new IllegalStateException("model is down"));

        assertThatIllegalStateException().isThrownBy(() -> handler.handle(ALERT));

        verify(incidents, never()).conclude(any(), any());
        verifyNoInteractions(announcer);
    }

    private Incident givenIncident(Conclusion conclusion, boolean announced) {
        Incident incident = new Incident(ID, ALERT, conclusion, announced, Alerts.NOON);
        given(incidents.open(ALERT)).willReturn(incident);
        return incident;
    }
}
