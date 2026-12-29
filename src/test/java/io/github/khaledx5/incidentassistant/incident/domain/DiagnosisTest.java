package io.github.khaledx5.incidentassistant.incident.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Citation;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Statement;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DiagnosisTest {

    private static final List<Evidence> EVIDENCE = List.of(
            new Evidence("kafka-lag", "Kafka lag", "Symptoms", "Lag grows.", false, false, 0.8),
            new Evidence("kafka-lag", "Kafka lag", "Fix", "Add consumers.", false, false, 0.7),
            // A long section is stored as several passages.
            new Evidence("kafka-lag", "Kafka lag", "Fix", "Up to one per partition.", false, false, 0.6));

    @Test
    void namesTheSourceOfEveryStatement() {
        ModelAnswer.Explanation explanation = new ModelAnswer.Explanation(
                new Claim("Too few consumers.", List.of(1)),
                List.of(new Claim("Add consumers.", List.of(3, 2)), new Claim("Watch the lag.", List.of(2, 1))));

        Diagnosis diagnosis = Diagnosis.of(explanation, EVIDENCE);

        Citation symptoms = new Citation("kafka-lag", "Kafka lag", "Symptoms");
        Citation fix = new Citation("kafka-lag", "Kafka lag", "Fix");
        assertThat(diagnosis.cause()).isEqualTo(new Statement("Too few consumers.", List.of(symptoms)));
        assertThat(diagnosis.nextSteps())
                .containsExactly(
                        new Statement("Add consumers.", List.of(fix)),
                        new Statement("Watch the lag.", List.of(symptoms, fix)));
    }

    @Test
    void namesTheChangesThatContradictEachOtherOnce() {
        List<Evidence> evidence = List.of(
                new Evidence("kafka-lag", "Kafka lag", "Symptoms", "Lag grows.", false, false, 0.8),
                new Evidence("may-a", "Change A", "Fix", "Wait.", true, true, 0.7),
                new Evidence("may-a", "Change A", "Fix", "Then check.", true, true, 0.7),
                new Evidence("may-b", "Change B", "Fix", "Restart.", true, true, 0.7));
        Claim claim = new Claim("Lag grows.", List.of(1));

        Diagnosis diagnosis = Diagnosis.of(new ModelAnswer.Explanation(claim, List.of(claim)), evidence);

        assertThat(diagnosis.conflicts())
                .containsExactly(new Citation("may-a", "Change A", "Fix"), new Citation("may-b", "Change B", "Fix"));
        assertThat(diagnosis.withAlsoCheck(evidence.getFirst()).conflicts()).isEqualTo(diagnosis.conflicts());
    }

    @Test
    void refusesAClaimWithoutASource() {
        assertInvalid(new Claim("Too few consumers.", List.of()), "No source given for: Too few consumers.");
        assertInvalid(new Claim("Too few consumers.", null), "No source given");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 4, Integer.MAX_VALUE})
    void refusesASourceTheModelWasNotGiven(int number) {
        assertInvalid(new Claim("Too few consumers.", List.of(1, number)), "Source " + number + " does not exist");
    }

    private static void assertInvalid(Claim claim, String reason) {
        Claim valid = new Claim("Lag grows.", List.of(1));

        assertThatExceptionOfType(InvalidCitationException.class)
                .isThrownBy(() -> Diagnosis.of(new ModelAnswer.Explanation(claim, List.of(valid)), EVIDENCE))
                .withMessageContaining(reason);
        assertThatExceptionOfType(InvalidCitationException.class)
                .isThrownBy(() -> Diagnosis.of(new ModelAnswer.Explanation(valid, List.of(valid, claim)), EVIDENCE))
                .withMessageContaining(reason);
    }

    @Test
    void anExplanationHasACauseAndANextStep() {
        Claim claim = new Claim("Too few consumers.", List.of(1));

        assertThatIllegalArgumentException().isThrownBy(() -> new ModelAnswer.Explanation(null, List.of(claim)));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModelAnswer.Explanation(claim, List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new Claim(" ", List.of(1)));
    }

    @Test
    void aClaimDropsWhatTheDatabaseCannotStore() {
        assertThat(new Claim("Lag\0 grows.", List.of(1)).text()).isEqualTo("Lag grows.");
        assertThatIllegalArgumentException().isThrownBy(() -> new Claim("\0", List.of(1)));
    }

    @Test
    void aRefusalNamesNoOtherDocument() {
        assertThat(Conclusion.notEnoughEvidence().withAlsoCheck(EVIDENCE.getFirst()))
                .isEqualTo(Conclusion.notEnoughEvidence());
    }

    @Test
    void onlyADiagnosedIncidentHasADiagnosis() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Conclusion(IncidentStatus.DIAGNOSED, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new Conclusion(IncidentStatus.PENDING, null));
    }
}
