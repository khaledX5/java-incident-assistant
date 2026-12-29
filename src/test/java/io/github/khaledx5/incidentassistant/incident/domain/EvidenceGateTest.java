package io.github.khaledx5.incidentassistant.incident.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EvidenceGateTest {

    private final EvidenceGate gate = new EvidenceGate(0.45);

    @Test
    void needsOneCloseEnoughPassage() {
        assertThat(gate.isEnough(List.of(evidence(0.2), evidence(0.45)))).isTrue();
        assertThat(gate.isEnough(List.of(evidence(0.44), evidence(0.44)))).isFalse();
        assertThat(gate.isEnough(List.of())).isFalse();
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, 1, -0.5, Double.NaN})
    void refusesALimitThatLetsEverythingOrNothingThrough(double minSimilarity) {
        assertThatIllegalArgumentException().isThrownBy(() -> new EvidenceGate(minSimilarity));
    }

    private static Evidence evidence(double similarity) {
        return new Evidence("kafka-lag", "Kafka lag", "Fix", "Add consumers.", false, similarity);
    }
}
