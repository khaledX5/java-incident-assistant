package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.ReciprocalRankFusion;
import io.github.khaledx5.incidentassistant.knowledge.domain.SearchQuery;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Answers a question with the chunks of runbooks and postmortems that fit it best.
 *
 * <p>Always searches by meaning, which finds a runbook that describes the problem in other words. When
 * the question contains an error code or a name, it also searches for exactly that and merges the two.
 * Searching for the ordinary words as well made the results worse in the retrieval evaluation.
 */
@Service
public class KnowledgeSearch {

    /**
     * How many chunks each search contributes at least. More than a caller usually asks for, so that a
     * chunk in the middle of both rankings is seen twice and can move up.
     */
    private static final int MIN_CANDIDATES = 20;

    private final Embedder embedder;
    private final ChunkSearch chunks;

    KnowledgeSearch(Embedder embedder, ChunkSearch chunks) {
        this.embedder = embedder;
        this.chunks = chunks;
    }

    public List<FoundChunk> search(SearchQuery query) {
        return search(query, embed(query.text()));
    }

    /**
     * The document with the chunk that fits best and what amends it, see {@link ChunkSearch#documentOf}. A
     * question often resembles only the part of a runbook that describes the problem, and not the part that
     * says what to do about it.
     */
    public List<FoundChunk> searchDocument(SearchQuery query) {
        float[] embedding = embed(query.text());
        return search(query, embedding).stream()
                .findFirst()
                .map(best -> chunks.documentOf(best, embedding, query.limit(), query.at()))
                .orElse(List.of());
    }

    /** The chunk that fits best of all documents except this one and those linked to it by an amendment. */
    public Optional<FoundChunk> searchElsewhere(String question, String documentId, Instant at) {
        return chunks.closestElsewhere(documentId, embed(question), at);
    }

    private float[] embed(String question) {
        return embedder.embed(List.of(question)).getFirst();
    }

    private List<FoundChunk> search(SearchQuery query, float[] embedding) {
        int candidates = Math.max(MIN_CANDIDATES, query.limit());
        List<FoundChunk> byMeaning = chunks.byMeaning(embedding, query.service(), candidates, query.at());
        List<FoundChunk> byWords = query.exactTokens()
                .map(tokens -> chunks.byWords(tokens, embedding, query.service(), candidates, query.at()))
                .orElse(List.of());
        return ReciprocalRankFusion.fuse(List.of(byMeaning, byWords)).stream()
                .limit(query.limit())
                .toList();
    }
}
