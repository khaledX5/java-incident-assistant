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
     * The document a chunk comes from, in reading order. When it has more chunks than the limit, the chunk
     * itself is kept and then those closest in meaning. The score is the similarity.
     */
    List<FoundChunk> documentOf(FoundChunk chunk, float[] embedding, int limit);
}
