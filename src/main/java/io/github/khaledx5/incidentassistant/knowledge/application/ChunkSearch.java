package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import java.util.List;
import java.util.Optional;

/** Finds stored chunks. Results are ordered from best to worst. */
public interface ChunkSearch {

    /** The chunks closest in meaning. The score is the cosine similarity, at most 1. */
    List<FoundChunk> byMeaning(float[] embedding, Optional<String> service, int limit);
}
