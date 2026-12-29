package io.github.khaledx5.incidentassistant.incident.infrastructure.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Citation;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Reference;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Statement;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import io.github.khaledx5.incidentassistant.incident.domain.MissingRunbook;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(JacksonAutoConfiguration.class)
@Import({PostgresTestConfiguration.class, PostgresIncidentStore.class})
class PostgresIncidentStoreIT {

    private static final Conclusion DIAGNOSED = Conclusion.diagnosed(
            new Diagnosis(new Statement("Too few consumers.", List.of()), List.of(), null, List.of()));

    @Autowired
    private PostgresIncidentStore store;

    @Autowired
    private JdbcClient database;

    @Test
    void opensAnIncidentForANewAlert() {
        Alert alert = Alerts.firing("f1");

        Incident incident = store.open(alert);

        assertThat(incident.id()).isNotNull();
        assertThat(incident.alert()).isEqualTo(alert);
        assertThat(incident.status()).isEqualTo(IncidentStatus.PENDING);
        assertThat(incident.receivedAt()).isNotNull();
    }

    @Test
    void keepsAnAlertWithoutOptionalFields() {
        Alert alert = new Alert("f1", "LagHigh", null, null, null, null, Alerts.NOON);

        assertThat(store.open(alert).alert()).isEqualTo(alert);
    }

    @Test
    void returnsTheSameIncidentForARepeatedAlert() {
        Incident first = store.open(Alerts.firing("f1"));

        assertThat(store.open(Alerts.firing("f1"))).isEqualTo(first);
    }

    @Test
    void remembersTheResultWhenTheAlertIsRepeated() {
        Incident incident = store.open(Alerts.firing("f1"));

        store.conclude(incident.id(), Conclusion.notEnoughEvidence());

        assertThat(store.open(Alerts.firing("f1")).conclusion()).isEqualTo(Conclusion.notEnoughEvidence());
    }

    @Test
    void countsRepeatedRefusalsAsOneMissingRunbook() {
        Instant later = Alerts.NOON.plusSeconds(3600);
        concluded("ClockSkew", "orders", Alerts.NOON, Conclusion.notEnoughEvidence());
        Incident latest = concluded("ClockSkew", "orders", later, Conclusion.notEnoughEvidence());

        assertThat(store.missingRunbooks(10))
                .containsExactly(new MissingRunbook("ClockSkew", "orders", 2, Alerts.NOON, later, latest.id()));
    }

    @Test
    void listsTheMostRepeatedMissingRunbooksFirst() {
        Instant later = Alerts.NOON.plusSeconds(3600);
        concluded("Rare", "orders", later, Conclusion.notEnoughEvidence());
        concluded("Often", "orders", Alerts.NOON, Conclusion.notEnoughEvidence());
        concluded("Often", "orders", Alerts.NOON, Conclusion.notEnoughEvidence());
        concluded("OnceLongAgo", "orders", Alerts.NOON, Conclusion.notEnoughEvidence());

        assertThat(store.missingRunbooks(10))
                .extracting(MissingRunbook::alertName)
                .containsExactly("Often", "Rare", "OnceLongAgo");
        assertThat(store.missingRunbooks(1))
                .extracting(MissingRunbook::alertName)
                .containsExactly("Often");
    }

    @Test
    void tellsTheMissingRunbooksOfTwoServicesApart() {
        concluded("ClockSkew", "orders", Alerts.NOON, Conclusion.notEnoughEvidence());
        concluded("ClockSkew", null, Alerts.NOON, Conclusion.notEnoughEvidence());
        concluded("ClockSkew", null, Alerts.NOON, Conclusion.notEnoughEvidence());
        concluded("ClockSkew", "orders", Alerts.NOON, DIAGNOSED);

        assertThat(store.missingRunbooks(10)).singleElement().satisfies(missing -> {
            assertThat(missing.service()).isNull();
            assertThat(missing.refusals()).isEqualTo(2);
        });
    }

    @Test
    void missesARunbookAgainWhenAnAlertIsRefusedAfterADiagnosis() {
        concluded("ClockSkew", "orders", Alerts.NOON, Conclusion.notEnoughEvidence());
        concluded("ClockSkew", "orders", Alerts.NOON, DIAGNOSED);
        assertThat(store.missingRunbooks(10)).isEmpty();

        concluded("ClockSkew", "orders", Alerts.NOON, Conclusion.notEnoughEvidence());

        assertThat(store.missingRunbooks(10))
                .singleElement()
                .satisfies(missing -> assertThat(missing.refusals()).isEqualTo(1));
    }

    @Test
    void missesNoRunbookForPendingAndRejectedAnswers() {
        store.open(Alerts.firing("f1"));
        concluded("ClockSkew", "orders", Alerts.NOON, Conclusion.answerRejected());

        assertThat(store.missingRunbooks(10)).isEmpty();
    }

    @Test
    void keepsTheFirstResult() {
        Incident incident = store.open(Alerts.firing("f1"));
        store.conclude(incident.id(), Conclusion.notEnoughEvidence());

        Incident second = store.conclude(incident.id(), Conclusion.answerRejected());

        assertThat(second.conclusion()).isEqualTo(Conclusion.notEnoughEvidence());
    }

    @Test
    void keepsADiagnosisWithItsCitations() {
        Citation citation = new Citation("kafka-lag", "Kafka lag", "Lag > Fix");
        Conclusion conclusion = Conclusion.diagnosed(new Diagnosis(
                new Statement("Too few \"consumers\".", List.of(citation)),
                List.of(new Statement("Add consumers.", List.of(citation, citation))),
                new Reference("rebalance", "Rebalance loop"),
                List.of(citation)));
        Incident incident = store.open(Alerts.firing("f1"));

        store.conclude(incident.id(), conclusion);

        assertThat(store.open(Alerts.firing("f1")).conclusion()).isEqualTo(conclusion);
    }

    @Test
    void readsADiagnosisFromBeforeOtherDocumentsAndConflictsWereNamed() {
        Incident incident = store.open(Alerts.firing("f1"));
        database.sql("UPDATE incident SET status = 'DIAGNOSED', diagnosis = :diagnosis::jsonb")
                .param("diagnosis", """
                        {"cause": {"text": "Too few consumers.", "citations": []}, "nextSteps": []}
                        """)
                .update();

        assertThat(store.find(incident.id()).orElseThrow().conclusion()).isEqualTo(DIAGNOSED);
    }

    @Test
    void opensANewIncidentWhenTheProblemComesBack() {
        Incident first = store.open(Alerts.firing("f1"));

        Incident second = store.open(Alerts.firing("f1", Alerts.NOON.plusSeconds(3600)));

        assertThat(second.id()).isNotEqualTo(first.id());
    }

    @Test
    void remembersThatAnIncidentWasAnnounced() {
        Incident incident = store.open(Alerts.firing("f1"));
        assertThat(incident.announced()).isFalse();

        store.markAnnounced(incident.id());

        assertThat(store.open(Alerts.firing("f1")).announced()).isTrue();
    }

    @Test
    void findsAnIncidentByItsId() {
        Incident incident = store.open(Alerts.firing("f1"));

        assertThat(store.find(incident.id())).contains(incident);
        assertThat(store.find(UUID.randomUUID())).isEmpty();
    }

    @Test
    void listsTheNewestIncidentsFirst() {
        Incident first = store.open(Alerts.firing("f1"));
        Incident second = store.open(Alerts.firing("f2"));
        Incident third = store.open(Alerts.firing("f3"));

        assertThat(store.latest(2)).containsExactly(third, second);
        assertThat(store.latest(10)).containsExactly(third, second, first);
    }

    @Test
    void tellsTwoAlertsThatStartedTogetherApart() {
        assertThat(store.open(Alerts.firing("f1")).id())
                .isNotEqualTo(store.open(Alerts.firing("f2")).id());
    }

    private Incident concluded(String name, String service, Instant startsAt, Conclusion conclusion) {
        Alert alert = new Alert(UUID.randomUUID().toString(), name, service, null, null, null, startsAt);
        return store.conclude(store.open(alert).id(), conclusion);
    }
}
