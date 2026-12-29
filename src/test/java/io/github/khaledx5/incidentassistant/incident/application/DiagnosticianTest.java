package io.github.khaledx5.incidentassistant.incident.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Claim;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Reference;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.EvidenceGate;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import io.micrometer.observation.tck.TestObservationRegistry;
import io.micrometer.observation.tck.TestObservationRegistryAssert;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DiagnosticianTest {

    private static final Alert ALERT = Alerts.firing("f1");
    private static final List<Evidence> GOOD_EVIDENCE = List.of(evidence(0.8));

    private final EvidenceSearch evidenceSearch = mock();
    private final DiagnosisModel model = mock();
    private final TestObservationRegistry observations = TestObservationRegistry.create();
    private final Diagnostician diagnostician =
            new Diagnostician(evidenceSearch, new EvidenceGate(0.45, 0.25), model, observations);

    @Test
    void doesNotEvenAskTheModelOnWeakEvidence() {
        given(evidenceSearch.findFor(ALERT)).willReturn(List.of(evidence(0.3)));

        assertThat(diagnostician.diagnose(ALERT)).isEqualTo(Conclusion.notEnoughEvidence());

        verifyNoInteractions(model);
        assertOutcome("refused_by_gate");
    }

    @Test
    void returnsTheExplanationOfTheModel() {
        ModelAnswer.Explanation explanation = explanationFrom(1);
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(model.explain(ALERT, GOOD_EVIDENCE)).willReturn(explanation);

        assertThat(diagnostician.diagnose(ALERT))
                .isEqualTo(Conclusion.diagnosed(Diagnosis.of(explanation, GOOD_EVIDENCE)));
        assertOutcome("diagnosed");
    }

    @Test
    void namesACloseSecondDocumentWithoutShowingItToTheModel() {
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(evidenceSearch.findElsewhere(ALERT, "kafka-lag")).willReturn(Optional.of(other(0.6)));
        given(model.explain(ALERT, GOOD_EVIDENCE)).willReturn(explanationFrom(1));

        assertThat(diagnostician.diagnose(ALERT).diagnosis().alsoCheck())
                .isEqualTo(new Reference("rebalance", "Rebalance loop"));
    }

    @Test
    void doesNotNameADocumentThatIsFarBehind() {
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(evidenceSearch.findElsewhere(ALERT, "kafka-lag")).willReturn(Optional.of(other(0.5)));
        given(model.explain(ALERT, GOOD_EVIDENCE)).willReturn(explanationFrom(1));

        assertThat(diagnostician.diagnose(ALERT).diagnosis().alsoCheck()).isNull();
    }

    @Test
    void doesNotPayForAnAnswerThatItCannotFinish() {
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(evidenceSearch.findElsewhere(ALERT, "kafka-lag")).willThrow(new IllegalStateException("no database"));

        assertThatIllegalStateException().isThrownBy(() -> diagnostician.diagnose(ALERT));

        verifyNoInteractions(model);
        assertOutcome("failed");
    }

    @Test
    void believesAModelThatFindsTheEvidenceTooWeak() {
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(model.explain(ALERT, GOOD_EVIDENCE)).willReturn(new ModelAnswer.NotEnoughEvidence());

        assertThat(diagnostician.diagnose(ALERT)).isEqualTo(Conclusion.notEnoughEvidence());
        assertOutcome("refused_by_model");
    }

    @Test
    void rejectsAnAnswerThatCannotBeUsed() {
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(model.explain(ALERT, GOOD_EVIDENCE)).willThrow(new UnusableAnswerException("not JSON", null));

        assertThat(diagnostician.diagnose(ALERT)).isEqualTo(Conclusion.answerRejected());
        assertOutcome("answer_rejected");
    }

    @Test
    void rejectsAnAnswerThatCitesASourceItWasNotGiven() {
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(model.explain(ALERT, GOOD_EVIDENCE)).willReturn(explanationFrom(1, 2));

        assertThat(diagnostician.diagnose(ALERT)).isEqualTo(Conclusion.answerRejected());
        assertOutcome("answer_rejected");
    }

    @Test
    void failsWhenTheModelCannotBeAsked() {
        given(evidenceSearch.findFor(ALERT)).willReturn(GOOD_EVIDENCE);
        given(model.explain(ALERT, GOOD_EVIDENCE)).willThrow(new IllegalStateException("model is down"));

        assertThatIllegalStateException().isThrownBy(() -> diagnostician.diagnose(ALERT));
        assertOutcome("failed");
    }

    @Test
    void hasNoOutcomeWhileItIsRunning() {
        given(evidenceSearch.findFor(ALERT)).willAnswer(call -> {
            assertThat(observations.getCurrentObservation().getContext().getLowCardinalityKeyValue("outcome"))
                    .isNull();
            return List.of();
        });

        diagnostician.diagnose(ALERT);

        assertOutcome("refused_by_gate");
    }

    private void assertOutcome(String outcome) {
        TestObservationRegistryAssert.assertThat(observations)
                .hasObservationWithNameEqualTo("incident.diagnosis")
                .that()
                .hasLowCardinalityKeyValue("outcome", outcome)
                .hasBeenStopped();
    }

    private static ModelAnswer.Explanation explanationFrom(Integer... sources) {
        Claim claim = new Claim("Too few consumers.", List.of(sources));
        return new ModelAnswer.Explanation(claim, List.of(claim));
    }

    private static Evidence other(double similarity) {
        return new Evidence("rebalance", "Rebalance loop", "Fix", "Raise the timeout.", false, false, similarity);
    }

    private static Evidence evidence(double similarity) {
        return new Evidence("kafka-lag", "Kafka lag", "Fix", "Add consumers.", false, false, similarity);
    }
}
