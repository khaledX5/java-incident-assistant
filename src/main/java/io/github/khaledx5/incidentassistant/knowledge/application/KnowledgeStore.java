package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.util.List;
import java.util.Optional;

/** Keeps the searchable form of every document. */
public interface KnowledgeStore {

    /** The {@link KnowledgeDocument#contentHash() content hash} of the stored version, if there is one. */
    Optional<String> contentHashOf(String documentId);

    /** Stores the document with its chunks, in place of any earlier version. All or nothing. */
    void replace(KnowledgeDocument document, List<EmbeddedChunk> chunks);
}
