package io.github.khaledx5.incidentassistant.incident.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import io.github.khaledx5.incidentassistant.incident.domain.MissingRunbook;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(MissingRunbookController.class)
class MissingRunbookControllerTest {

    private static final UUID LATEST = UUID.fromString("0193f5a0-0000-7000-8000-000000000001");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private IncidentStore incidents;

    @Test
    void listsWhatIsMissing() {
        given(incidents.missingRunbooks(20))
                .willReturn(List.of(new MissingRunbook(
                        "ClockSkew", "orders", 3, Alerts.NOON, Alerts.NOON.plusSeconds(3600), LATEST)));

        assertThat(mvc.get().uri("/api/v1/missing-runbooks"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        [{
                          "alertName": "ClockSkew",
                          "service": "orders",
                          "refusals": 3,
                          "firstSeen": "2026-12-24T12:00:00Z",
                          "lastSeen": "2026-12-24T13:00:00Z",
                          "latestIncident": "0193f5a0-0000-7000-8000-000000000001"
                        }]
                        """);
    }

    @Test
    void listsAsManyAsAskedFor() {
        assertThat(mvc.get().uri("/api/v1/missing-runbooks?limit=100")).hasStatusOk();

        verify(incidents).missingRunbooks(100);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "101", "many"})
    void refusesAnInvalidLimit(String limit) {
        assertThat(mvc.get().uri("/api/v1/missing-runbooks?limit={limit}", limit))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(incidents);
    }
}
