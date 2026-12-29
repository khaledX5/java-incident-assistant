package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Finds stored chunks. Results are ordered from best to worst. An amendment that is not valid yet at the given
 * time does not exist for any of these searches.
 */
public interface ChunkSearch {

    /** The chunks closest in meaning. The score is the similarity. */
    List<FoundChunk> byMeaning(float[] embedding, Optional<String> service, int limit, Instant at);

    /**
     * The chunks that share words with the text, the best match first. One shared word is enough,
     * because an alert always has words that no runbook repeats.
     *
     * @param embedding the embedding of the whole question, to tell how similar each chunk is to it
     */
    List<FoundChunk> byWords(String text, float[] embedding, Optional<String> service, int limit, Instant at);

    /**
     * The document a chunk comes from, together with its amendments or the document it amends. The original
     * comes first, every document is in reading order. A section that an amendment writes anew is left out of
     * the original and of every older amendment, with everything below it, also when it holds the chunk itself.
     * The new section counts as at least as similar as what it replaces.
     *
     * <p>Two amendments with the same date, or both without one, do not replace each other. Which of them is
     * right is not for a search to guess, so both are returned and marked as contested.
     *
     * <p>When there are more chunks than the limit, the chunk itself is kept, then the closest one of each
     * document, then the new and the contested sections, then the others by meaning. The score is the similarity.
     */
    List<FoundChunk> documentOf(FoundChunk chunk, float[] embedding, int limit, Instant at);

    /** The chunk closest in meaning that {@link #documentOf} would not return for a chunk of this document. */
    Optional<FoundChunk> closestElsewhere(String documentId, float[] embedding, Instant at);
}
