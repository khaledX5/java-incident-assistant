package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;

/** The message on {@link KnowledgeTopics#DOCUMENTS}. Kept apart from the domain so each can change alone. */
record DocumentSubmitted(String id, DocumentType type, String title, String service, String content) {

    static DocumentSubmitted from(KnowledgeDocument document) {
        return new DocumentSubmitted(
                document.id(), document.type(), document.title(), document.service(), document.content());
    }
}
