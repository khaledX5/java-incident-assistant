package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import java.util.List;
import java.util.Optional;

/** Finds stored chunks. Results are ordered from best to worst. */
public interface ChunkSearch {

    /** The chunks closest in meaning. The score is the similarity. */
    List<FoundChunk> byMeaning(float[] embedding, Optional<String> service, int limit);

    /**
     * The chunks that share words with the text, the best match first. One shared word is enough,
     * because an alert always has words that no runbook repeats.
     *
     * @param embedding the embedding of the whole question, to tell how similar each chunk is to it
     */
    List<FoundChunk> byWords(String text, float[] embedding, Optional<String> service, int limit);

    /**
     * The document a chunk comes from, together with its amendments or the document it amends. The original
     * comes first, every document is in reading order. A section of the original that an amendment writes
     * anew is left out with everything below it, also when it holds the chunk itself. The
     * new section counts as at least as similar as what it replaces.
     *
     * <p>When there are more chunks than the limit, the chunk itself is kept, then the closest one of each
     * document, then the new sections, then the others by meaning. The score is the similarity.
     */
    List<FoundChunk> documentOf(FoundChunk chunk, float[] embedding, int limit);

    /** The chunk closest in meaning that {@link #documentOf} would not return for a chunk of this document. */
    Optional<FoundChunk> closestElsewhere(String documentId, float[] embedding);
}
