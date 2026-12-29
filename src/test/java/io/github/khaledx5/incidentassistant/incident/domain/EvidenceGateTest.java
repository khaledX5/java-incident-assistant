package io.github.khaledx5.incidentassistant.incident.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EvidenceGateTest {

    private final EvidenceGate gate = new EvidenceGate(0.45, 0.25);

    @Test
    void needsOneCloseEnoughPassage() {
        assertThat(gate.isEnough(List.of(evidence(0.2), evidence(0.45)))).isTrue();
        assertThat(gate.isEnough(List.of(evidence(0.44), evidence(0.44)))).isFalse();
        assertThat(gate.isEnough(List.of())).isFalse();
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, 1, -0.5, Double.NaN})
    void refusesALimitThatLetsEverythingOrNothingThrough(double minSimilarity) {
        assertThatIllegalArgumentException().isThrownBy(() -> new EvidenceGate(minSimilarity, 0.25));
    }

    @Test
    void aCloseSecondIsSimilarEnoughAndNotFarBehind() {
        List<Evidence> evidence = List.of(evidence(0.3), evidence(0.75));

        assertThat(gate.isCloseSecond(evidence(0.5), evidence)).isTrue();
        assertThat(gate.isCloseSecond(evidence(0.9), evidence)).isTrue();
        assertThat(gate.isCloseSecond(evidence(0.49), evidence)).isFalse();
        assertThat(gate.isCloseSecond(evidence(0.44), List.of(evidence(0.45)))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 1, Double.NaN})
    void refusesALeadThatMakesNoSense(double maxLead) {
        assertThatIllegalArgumentException().isThrownBy(() -> new EvidenceGate(0.45, maxLead));
    }

    private static Evidence evidence(double similarity) {
        return new Evidence("kafka-lag", "Kafka lag", "Fix", "Add consumers.", false, false, similarity);
    }
}
