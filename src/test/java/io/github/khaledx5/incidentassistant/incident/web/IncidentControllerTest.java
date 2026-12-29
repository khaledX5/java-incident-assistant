package io.github.khaledx5.incidentassistant.incident.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Citation;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Reference;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Statement;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(IncidentController.class)
class IncidentControllerTest {

    private static final UUID ID = UUID.fromString("0193f5a0-0000-7000-8000-000000000001");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private IncidentStore incidents;

    @Test
    void showsADiagnosisWithItsSources() {
        Citation citation = new Citation("kafka-lag", "Kafka lag", "Fix");
        Diagnosis diagnosis = new Diagnosis(
                new Statement("Too few consumers.", List.of(citation)),
                List.of(new Statement("Add consumers.", List.of(citation))),
                new Reference("rebalance", "Rebalance loop"),
                List.of(new Citation("may-a", "Change A", "Fix")));
        given(incidents.find(ID)).willReturn(Optional.of(incident(Conclusion.diagnosed(diagnosis))));

        assertThat(mvc.get().uri("/api/v1/incidents/{id}", ID))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {
                          "id": "0193f5a0-0000-7000-8000-000000000001",
                          "status": "DIAGNOSED",
                          "alert": {
                            "fingerprint": "f1",
                            "name": "LagHigh",
                            "service": "orders",
                            "severity": "critical",
                            "summary": "Orders are late",
                            "description": "Lag is 50000",
                            "startsAt": "2026-12-24T12:00:00Z"
                          },
                          "diagnosis": {
                            "cause": {
                              "text": "Too few consumers.",
                              "citations": [{"documentId": "kafka-lag", "title": "Kafka lag", "section": "Fix"}]
                            },
                            "nextSteps": [{
                              "text": "Add consumers.",
                              "citations": [{"documentId": "kafka-lag", "title": "Kafka lag", "section": "Fix"}]
                            }],
                            "alsoCheck": {"documentId": "rebalance", "title": "Rebalance loop"},
                            "conflicts": [{"documentId": "may-a", "title": "Change A", "section": "Fix"}]
                          },
                          "receivedAt": "2026-12-24T12:00:00Z"
                        }
                        """);
    }

    @Test
    void showsAnIncidentThatIsStillPending() {
        given(incidents.find(ID)).willReturn(Optional.of(incident(null)));

        assertThat(mvc.get().uri("/api/v1/incidents/{id}", ID))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.status", status -> assertThat(status).isEqualTo("PENDING"))
                .hasPathSatisfying(
                        "$.diagnosis", diagnosis -> assertThat(diagnosis).isNull());
    }

    @Test
    void answersNotFoundForAnUnknownIncident() {
        given(incidents.find(ID)).willReturn(Optional.empty());

        assertThat(mvc.get().uri("/api/v1/incidents/{id}", ID))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void listsTheLatestTwentyUnlessAskedForMore() {
        given(incidents.latest(20)).willReturn(List.of(incident(null)));
        given(incidents.latest(100)).willReturn(List.of(incident(null), incident(null)));

        assertThat(mvc.get().uri("/api/v1/incidents"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$")
                .asArray()
                .hasSize(1);
        assertThat(mvc.get().uri("/api/v1/incidents?limit=100"))
                .bodyJson()
                .extractingPath("$")
                .asArray()
                .hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/incidents?limit=0", "/api/v1/incidents?limit=101", "/api/v1/incidents/not-an-id"})
    void refusesInvalidParameters(String uri) {
        assertThat(mvc.get().uri(uri)).hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(incidents);
    }

    private static Incident incident(Conclusion conclusion) {
        return new Incident(ID, Alerts.firing("f1"), conclusion, false, Alerts.NOON);
    }
}
