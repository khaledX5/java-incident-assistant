package io.github.khaledx5.incidentassistant.incident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.khaledx5.incidentassistant.FakeChatModel;
import io.github.khaledx5.incidentassistant.FakeEmbeddingModel;
import io.github.khaledx5.incidentassistant.IntegrationTest;
import io.github.khaledx5.incidentassistant.TopicReader;
import io.github.khaledx5.incidentassistant.incident.application.AlertPublisher;
import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Citation;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.kafka.KafkaContainer;

/** The path of an alert from Kafka through search and model to a stored diagnosis. */
@IntegrationTest
class DiagnosisIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    private AlertPublisher alerts;

    @Autowired
    private IncidentStore incidents;

    @Autowired
    private DocumentIndexer documents;

    @Autowired
    private FakeEmbeddingModel embeddingModel;

    @Autowired
    private FakeChatModel chatModel;

    @Autowired
    private KafkaContainer broker;

    @Autowired
    private MockMvcTester mvc;

    @Test
    void diagnosesAnAlertFromARunbook() {
        givenRunbook("QueueStuck", "Restart the worker.");
        chatModel.answerForAlert("QueueStuck", () -> """
                {"enoughEvidence": true,
                 "cause": {"text": "The worker hangs.", "sources": [1]},
                 "nextSteps": [{"text": "Restart it.", "sources": [1]}]}
                """);

        Conclusion conclusion = conclusionFor("QueueStuck");

        assertThat(conclusion.status()).isEqualTo(IncidentStatus.DIAGNOSED);
        assertThat(conclusion.diagnosis().cause().text()).isEqualTo("The worker hangs.");
        assertThat(conclusion.diagnosis().nextSteps().getFirst().citations())
                .containsExactly(new Citation("queuestuck", "QueueStuck runbook", "Fix"));
    }

    @Test
    void showsTheModelTheAmendmentInsteadOfWhatItReplaces() {
        givenRunbook("ValveJammed", "Hit it with a hammer.");
        documents.index(
                new KnowledgeDocument(
                        "valvejammed-change",
                        DocumentType.RUNBOOK,
                        "Change of May",
                        "orders",
                        "# Fix\nValveJammed: Use oil.",
                        Optional.of("valvejammed")),
                Alerts.NOON);
        chatModel.answerForAlert("ValveJammed", () -> "{\"enoughEvidence\": false}");

        conclusionFor("ValveJammed");

        assertThat(chatModel.promptForAlert("ValveJammed").getUserMessage().getText())
                .contains("Use oil.", "\"amendment\":true")
                .doesNotContain("hammer");
    }

    @Test
    void announcesEveryResult() {
        Incident incident = concludedIncidentFor("ParkingLotFull");

        String message = new TopicReader(broker)
                .awaitMessage("incidents.diagnosed", incident.id().toString());

        assertThat(message)
                .contains(
                        "\"alertName\":\"ParkingLotFull\"", "\"status\":\"NOT_ENOUGH_EVIDENCE\"", "\"diagnosis\":null");
    }

    @Test
    void refusesToDiagnoseWhatNoRunbookCovers() {
        assertThat(conclusionFor("CoffeeMachineEmpty")).isEqualTo(Conclusion.notEnoughEvidence());
    }

    @Test
    void countsRefusedDiagnosesForPrometheus() {
        conclusionFor("LiftOutOfOrder");

        assertThat(mvc.get().uri("/actuator/prometheus"))
                .hasStatusOk()
                .bodyText()
                .containsPattern("incident_diagnosis_seconds_count\\{[^}]*outcome=\"refused_by_gate\"");
    }

    private void givenRunbook(String topic, String fix) {
        embeddingModel.treatAsAlike(topic);
        documents.index(
                new KnowledgeDocument(
                        topic.toLowerCase(Locale.ROOT),
                        DocumentType.RUNBOOK,
                        topic + " runbook",
                        "orders",
                        "# Fix\n" + topic + ": " + fix),
                Alerts.NOON);
    }

    private Conclusion conclusionFor(String alertName) {
        return concludedIncidentFor(alertName).conclusion();
    }

    private Incident concludedIncidentFor(String alertName) {
        Alert alert = new Alert("diagnosis-" + alertName, alertName, "orders", null, null, null, Alerts.NOON);
        alerts.publish(alert);
        return await().atMost(TIMEOUT).until(() -> incidents.open(alert), incident -> incident.conclusion() != null);
    }
}
