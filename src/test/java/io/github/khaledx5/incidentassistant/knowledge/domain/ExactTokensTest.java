package io.github.khaledx5.incidentassistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ExactTokensTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "53100",
                "PSP-4010",
                "CommitFailedException",
                "max_slot_wal_keep_size",
                "leakDetectionThreshold",
                "WAL"
            })
    void recognisesCodesAndNames(String token) {
        assertThat(ExactTokens.in("we saw " + token + " again")).isEqualTo(token);
    }

    @Test
    void keepsAllTokensInOrder() {
        assertThat(ExactTokens.in("Orders fail with SQLSTATE 53100 at night")).isEqualTo("SQLSTATE 53100");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Why did a buyer pay two times?", "Can I restart it"})
    void findsNothingInOrdinaryLanguage(String text) {
        assertThat(ExactTokens.in(text)).isEmpty();
    }
}
