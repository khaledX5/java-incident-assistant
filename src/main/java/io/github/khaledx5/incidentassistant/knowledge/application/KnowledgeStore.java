package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Instant;
import java.util.List;

/** Keeps the searchable form of every document. */
public interface KnowledgeStore {

    /**
     * Whether exactly this version is stored, see {@link KnowledgeDocument#contentHash()}. If so, it now
     * counts as submitted at the given time, unless it already had a later one.
     */
    boolean confirmUnchanged(KnowledgeDocument document, Instant submittedAt);

    /**
     * Stores the document with its chunks, in place of the stored version. All or nothing.
     *
     * @return false when the stored version was submitted later; then nothing changes
     */
    boolean replace(KnowledgeDocument document, Instant submittedAt, List<EmbeddedChunk> chunks);
}
