package io.github.khaledx5.incidentassistant.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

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
    void mergesBothSearchesAndKeepsTheBest() {
        given(embedder.embed(List.of("disk full"))).willReturn(List.of(EMBEDDING));
        given(chunks.byMeaning(EMBEDDING, SERVICE, 20)).willReturn(List.of(chunk(1), chunk(2)));
        given(chunks.byWords("disk full", SERVICE, 20)).willReturn(List.of(chunk(3), chunk(2)));

        assertThat(search.search(new SearchQuery("disk full", SERVICE, 2)))
                .extracting(FoundChunk::id)
                .containsExactly(2L, 1L);
    }

    @Test
    void asksEachSearchForAsManyChunksAsTheCallerWants() {
        given(embedder.embed(List.of("disk full"))).willReturn(List.of(EMBEDDING));

        search.search(new SearchQuery("disk full", SERVICE, 50));

        verify(chunks).byMeaning(EMBEDDING, SERVICE, 50);
        verify(chunks).byWords("disk full", SERVICE, 50);
    }

    private static FoundChunk chunk(long id) {
        return new FoundChunk(id, "database-full", "Database is full", "Fix", "text " + id, 0.5);
    }
}
