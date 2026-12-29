package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.application.EvidenceSearch;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.EvidenceGate;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Checks the configured gate with the real embedding model on 20 labelled alerts, 8 of them about things
 * no sample document covers.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.kafka.listener.auto-startup=false", "spring.kafka.admin.auto-create=false"})
@Import(PostgresTestConfiguration.class)
class EvidenceGateEvaluationIT {

    @Autowired
    private DocumentIndexer indexer;

    @Autowired
    private EvidenceSearch evidenceSearch;

    @Autowired
    private EvidenceGate gate;

    @Test
    void letsOnlyCoveredAlertsThrough() {
        EvaluationData.indexDocuments(indexer);
        List<LabelledAlert> alerts = EvaluationData.alerts();
        assertThat(alerts).hasSize(20);

        assertSoftly(softly -> alerts.forEach(alert -> {
            List<Evidence> evidence = evidenceSearch.findFor(alert.toAlert());
            softly.assertThat(gate.isEnough(evidence)).as(alert.name()).isEqualTo(alert.isCovered());
            if (alert.isCovered()) {
                softly.assertThat(evidence.getFirst().documentId())
                        .as("best source for " + alert.name())
                        .isEqualTo(alert.expected());
            }
        }));
    }

    /** PaymentsFailAndRepeat is missing: its second document is too far behind. */
    @Test
    void namesTheOtherRunbookOfMostAlertsWithTwoProblems() {
        EvaluationData.indexDocuments(indexer);

        assertThat(EvaluationData.splitAlerts())
                .filteredOn(alert -> {
                    List<Evidence> evidence = evidenceSearch.findFor(alert.toAlert());
                    return alsoCheck(alert.toAlert(), evidence)
                            .filter(other -> alert.expected()
                                    .containsAll(List.of(evidence.getFirst().documentId(), other)))
                            .isPresent();
                })
                .extracting(SplitAlert::name)
                .containsExactlyInAnyOrder(
                        "CatalogPodUnstable",
                        "CheckoutDatabaseConnections",
                        "GatewayCertificateAndRelease",
                        "KafkaBrokerLostAndLag",
                        "OrdersConsumerUnstable");
    }

    /** One of twelve is named although the first runbook is enough: a rebalance loop also makes consumers late. */
    @Test
    void rarelyNamesAnotherRunbookWhenOneIsEnough() {
        EvaluationData.indexDocuments(indexer);

        assertThat(EvaluationData.alerts())
                .filteredOn(LabelledAlert::isCovered)
                .filteredOn(alert -> alsoCheck(alert.toAlert(), evidenceSearch.findFor(alert.toAlert()))
                        .isPresent())
                .extracting(LabelledAlert::name)
                .containsExactly("KafkaGroupRebalancing");
    }

    private Optional<String> alsoCheck(Alert alert, List<Evidence> evidence) {
        return evidenceSearch
                .findElsewhere(alert, evidence.getFirst().documentId())
                .filter(other -> gate.isCloseSecond(other, evidence))
                .map(Evidence::documentId);
    }

    /** A cause or a fix that the model was not shown cannot be in its answer. */
    @Test
    void showsTheDiagnosisAndTheFixOfTheRightRunbook() {
        EvaluationData.indexDocuments(indexer);

        assertSoftly(softly -> EvaluationData.alerts().stream()
                .filter(LabelledAlert::isCovered)
                .forEach(alert -> softly.assertThat(evidenceSearch.findFor(alert.toAlert()))
                        .as("evidence for " + alert.name())
                        .filteredOn(passage -> passage.documentId().equals(alert.expected()))
                        .extracting(Evidence::section)
                        .contains("Diagnosis", "Mitigation")));
    }
}
