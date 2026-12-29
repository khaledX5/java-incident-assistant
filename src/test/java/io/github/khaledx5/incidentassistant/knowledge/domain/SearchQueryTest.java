package io.github.khaledx5.incidentassistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SearchQueryTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " \n"})
    void rejectsABlankText(String text) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SearchQuery(text, Optional.empty(), 5, Instant.EPOCH));
    }

    @Test
    void rejectsALimitBelowOne() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SearchQuery("disk full", Optional.empty(), 0, Instant.EPOCH));
    }
}
