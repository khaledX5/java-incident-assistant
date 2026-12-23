package io.github.khaledx5.incidentassistant.incident.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class AlertTest {

    private static final Instant NOON = Instant.parse("2026-12-24T12:00:00Z");

    @Test
    void describesTheProblemWithEverythingItKnows() {
        assertThat(alert("Orders are late", "Lag is 50000").text()).isEqualTo("LagHigh\nOrders are late\nLag is 50000");
        assertThat(alert(null, " ").text()).isEqualTo("LagHigh");
    }

    @Test
    void cutsALongDescriptionInsteadOfLosingTheAlert() {
        assertThat(alert(null, "x".repeat(5_000)).description()).hasSize(2_000);
        assertThat(alert(null, "x".repeat(1_999) + "\uD83D\uDD25").description())
                .isEqualTo("x".repeat(1_999));
    }

    @Test
    void dropsCharactersTheDatabaseCannotStore() {
        assertThat(alert("a\0b", null).summary()).isEqualTo("ab");
    }

    @Test
    void keepsTheStartAsPreciseAsTheDatabaseDoes() {
        Alert alert = new Alert("f1", "LagHigh", null, null, null, null, NOON.plusNanos(1_999));

        assertThat(alert.startsAt()).isEqualTo(NOON.plusNanos(1_000));
    }

    @Test
    void needsAFingerprintANameAndAStart() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Alert(" ", "LagHigh", null, null, null, null, NOON))
                .withMessageContaining("fingerprint");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Alert("f1", null, null, null, null, null, NOON))
                .withMessageContaining("name");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Alert("f1", "LagHigh", null, null, null, null, null))
                .withMessageContaining("startsAt");
    }

    private static Alert alert(String summary, String description) {
        return new Alert("f1", "LagHigh", "orders", "critical", summary, description, NOON);
    }
}
