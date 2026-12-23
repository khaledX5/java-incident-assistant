package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import java.util.List;
import java.util.Optional;

/** Finds stored chunks. Results are ordered from best to worst. */
public interface ChunkSearch {

    /** The chunks closest in meaning. The score is the cosine similarity, at most 1. */
    List<FoundChunk> byMeaning(float[] embedding, Optional<String> service, int limit);

    /**
     * The chunks that share words with the text, the best match first. One shared word is enough,
     * because an alert always has words that no runbook repeats.
     */
    List<FoundChunk> byWords(String text, Optional<String> service, int limit);
}
