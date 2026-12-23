package io.github.khaledx5.incidentassistant.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.SearchQuery;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class KnowledgeSearchTest {

    private static final float[] EMBEDDING = {1, 2};
    private static final Optional<String> SERVICE = Optional.of("checkout");

    private final Embedder embedder = mock();
    private final ChunkSearch chunks = mock();
    private final KnowledgeSearch search = new KnowledgeSearch(embedder, chunks);

    @Test
    void searchesWithTheEmbeddingOfTheQuestion() {
        FoundChunk found = new FoundChunk(1, "database-full", "Database is full", "Fix", "Delete files.", 0.8);
        given(embedder.embed(List.of("disk full"))).willReturn(List.of(EMBEDDING));
        given(chunks.byMeaning(EMBEDDING, SERVICE, 5)).willReturn(List.of(found));

        assertThat(search.search(new SearchQuery("disk full", SERVICE, 5))).containsExactly(found);
    }
}
