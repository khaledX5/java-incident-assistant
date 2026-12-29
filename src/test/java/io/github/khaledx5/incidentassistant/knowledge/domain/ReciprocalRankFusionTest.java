package io.github.khaledx5.incidentassistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReciprocalRankFusionTest {

    @Test
    void prefersAChunkThatBothRankingsContain() {
        List<FoundChunk> fused =
                ReciprocalRankFusion.fuse(List.of(List.of(chunk(1), chunk(2)), List.of(chunk(3), chunk(2))));

        assertThat(fused).extracting(FoundChunk::id).containsExactly(2L, 1L, 3L);
        assertThat(fused.getFirst().score()).isCloseTo(2.0 / 62, within(1e-12));
        assertThat(fused.getLast().score()).isCloseTo(1.0 / 61, within(1e-12));
    }

    @Test
    void keepsTheOrderOfASingleRanking() {
        assertThat(ReciprocalRankFusion.fuse(List.of(List.of(chunk(3), chunk(1), chunk(2)), List.of())))
                .extracting(FoundChunk::id)
                .containsExactly(3L, 1L, 2L);
    }

    @Test
    void returnsNothingForEmptyRankings() {
        assertThat(ReciprocalRankFusion.fuse(List.of(List.of(), List.of()))).isEmpty();
    }

    private static FoundChunk chunk(long id) {
        return new FoundChunk(id, "document", "Title", "Section", "text " + id, false, false, 0.5, 0.5);
    }
}
