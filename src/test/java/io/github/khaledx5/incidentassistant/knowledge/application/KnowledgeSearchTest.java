package io.github.khaledx5.incidentassistant.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.SearchQuery;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class KnowledgeSearchTest {

    private static final String QUESTION = "orders fail with SQLSTATE 53100";
    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final float[] EMBEDDING = {1, 2};
    private static final Optional<String> SERVICE = Optional.of("checkout");

    private final Embedder embedder = mock();
    private final ChunkSearch chunks = mock();
    private final KnowledgeSearch search = new KnowledgeSearch(embedder, chunks);

    @Test
    void mergesBothSearchesAndKeepsTheBest() {
        given(embedder.embed(List.of(QUESTION))).willReturn(List.of(EMBEDDING));
        given(chunks.byMeaning(EMBEDDING, SERVICE, 20, NOW)).willReturn(List.of(chunk(1), chunk(2)));
        given(chunks.byWords("SQLSTATE 53100", EMBEDDING, SERVICE, 20, NOW)).willReturn(List.of(chunk(3), chunk(2)));

        assertThat(search.search(new SearchQuery(QUESTION, SERVICE, 2, NOW)))
                .extracting(FoundChunk::id)
                .containsExactly(2L, 1L);
    }

    @Test
    void asksEachSearchForAsManyChunksAsTheCallerWants() {
        given(embedder.embed(List.of(QUESTION))).willReturn(List.of(EMBEDDING));

        search.search(new SearchQuery(QUESTION, SERVICE, 50, NOW));

        verify(chunks).byMeaning(EMBEDDING, SERVICE, 50, NOW);
        verify(chunks).byWords("SQLSTATE 53100", EMBEDDING, SERVICE, 50, NOW);
    }

    @Test
    void searchesOnlyByMeaningWithoutAnExactToken() {
        given(embedder.embed(List.of("orders fail"))).willReturn(List.of(EMBEDDING));
        given(chunks.byMeaning(EMBEDDING, SERVICE, 20, NOW)).willReturn(List.of(chunk(1)));

        assertThat(search.search(new SearchQuery("orders fail", SERVICE, 5, NOW)))
                .extracting(FoundChunk::id)
                .containsExactly(1L);
        verify(chunks, never()).byWords(any(), any(), any(), anyInt(), any());
    }

    @Test
    void returnsTheDocumentOfTheBestChunk() {
        given(embedder.embed(List.of("orders fail"))).willReturn(List.of(EMBEDDING));
        given(chunks.byMeaning(EMBEDDING, SERVICE, 20, NOW)).willReturn(List.of(chunk(2), chunk(7)));
        given(chunks.documentOf(any(), eq(EMBEDDING), eq(3), eq(NOW))).willReturn(List.of(chunk(1), chunk(2)));

        assertThat(search.searchDocument(new SearchQuery("orders fail", SERVICE, 3, NOW)))
                .extracting(FoundChunk::id)
                .containsExactly(1L, 2L);
        verify(chunks).documentOf(argThat(best -> best.id() == 2), eq(EMBEDDING), eq(3), eq(NOW));
    }

    @Test
    void returnsNoDocumentWhenNothingWasFound() {
        given(embedder.embed(List.of("orders fail"))).willReturn(List.of(EMBEDDING));

        assertThat(search.searchDocument(new SearchQuery("orders fail", SERVICE, 3, NOW)))
                .isEmpty();
    }

    @Test
    void looksForTheBestChunkOfAnyOtherDocument() {
        given(embedder.embed(List.of(QUESTION))).willReturn(List.of(EMBEDDING));
        given(chunks.closestElsewhere("database-full", EMBEDDING, NOW)).willReturn(Optional.of(chunk(9)));

        assertThat(search.searchElsewhere(QUESTION, "database-full", NOW)).contains(chunk(9));
    }

    private static FoundChunk chunk(long id) {
        return new FoundChunk(id, "database-full", "Database is full", "Fix", "text " + id, false, false, 0.5, 0.5);
    }
}
