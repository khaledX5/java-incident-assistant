package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;

/** Hands a document over to be indexed in the background. */
public interface DocumentPublisher {

    /**
     * Returns once the document is safely queued.
     *
     * @throws DocumentNotQueuedException when it could not be queued; sending it again is safe
     */
    void publish(KnowledgeDocument document);
}
