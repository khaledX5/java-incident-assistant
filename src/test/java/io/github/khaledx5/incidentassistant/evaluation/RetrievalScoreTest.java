package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.khaledx5.incidentassistant.evaluation.RetrievalScore.Answer;
import java.util.List;
import org.junit.jupiter.api.Test;

class RetrievalScoreTest {

    @Test
    void averagesOverAllQuestions() {
        Answer first = new Answer(List.of("a"), List.of("a", "b"));
        Answer second = new Answer(List.of("a", "c"), List.of("b", "a"));
        Answer missed = new Answer(List.of("a"), List.of("b"));

        assertThat(RetrievalScore.of(List.of(first, second, missed, missed)))
                .isEqualTo(new RetrievalScore((1 + 0.5) / 4, (1 + 0.5) / 4));
    }

    @Test
    void countsOnlyTheFirstFiveResultsForRecall() {
        Answer sixth = new Answer(List.of("x"), List.of("a", "b", "c", "d", "e", "x"));

        assertThat(RetrievalScore.of(List.of(sixth))).isEqualTo(new RetrievalScore(0, 1.0 / 6));
    }

    @Test
    void needsAtLeastOneQuestion() {
        assertThatIllegalArgumentException().isThrownBy(() -> RetrievalScore.of(List.of()));
    }
}
