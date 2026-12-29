package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Instant;
import java.util.Optional;

/**
 * The message on {@link KnowledgeTopics#DOCUMENTS}. Kept apart from the domain so each can change alone.
 *
 * @param amends null when the document amends no other
 * @param effectiveFrom null when the document amends no other or has no date
 * @param submittedAt when the document was accepted. Part of the message and not only its Kafka timestamp,
 *     because that one is new when a message is sent again from the dead-letter topic. Null in messages from
 *     before the field existed.
 */
record DocumentSubmitted(
        String id,
        DocumentType type,
        String title,
        String service,
        String content,
        String amends,
        Instant effectiveFrom,
        Instant submittedAt) {

    static DocumentSubmitted from(KnowledgeDocument document, Instant submittedAt) {
        return new DocumentSubmitted(
                document.id(),
                document.type(),
                document.title(),
                document.service(),
                document.content(),
                document.amends().orElse(null),
                document.effectiveFrom().orElse(null),
                submittedAt);
    }

    /** @throws IllegalArgumentException when another producer sent something that is not a valid document */
    KnowledgeDocument toDocument() {
        return new KnowledgeDocument(
                id, type, title, service, content, Optional.ofNullable(amends), Optional.ofNullable(effectiveFrom));
    }
}
