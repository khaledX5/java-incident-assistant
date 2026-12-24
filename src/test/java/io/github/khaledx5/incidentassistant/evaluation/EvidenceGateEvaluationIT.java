package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.application.EvidenceSearch;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.EvidenceGate;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import java.util.List;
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
        EvaluationData.documents().forEach(indexer::index);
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

    /** A cause or a fix that the model was not shown cannot be in its answer. */
    @Test
    void showsTheDiagnosisAndTheFixOfTheRightRunbook() {
        EvaluationData.documents().forEach(indexer::index);

        assertSoftly(softly -> EvaluationData.alerts().stream()
                .filter(LabelledAlert::isCovered)
                .forEach(alert -> softly.assertThat(evidenceSearch.findFor(alert.toAlert()))
                        .as("evidence for " + alert.name())
                        .filteredOn(passage -> passage.documentId().equals(alert.expected()))
                        .extracting(Evidence::section)
                        .contains("Diagnosis", "Mitigation")));
    }
}
