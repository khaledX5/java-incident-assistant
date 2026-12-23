package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.util.List;

/** Keeps the searchable form of every document. */
public interface KnowledgeStore {

    /** Stores the document with its chunks, in place of any earlier version. All or nothing. */
    void replace(KnowledgeDocument document, List<EmbeddedChunk> chunks);
}
