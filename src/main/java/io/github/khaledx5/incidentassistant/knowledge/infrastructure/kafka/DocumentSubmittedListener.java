package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Indexes submitted documents.
 *
 * <p>Kafka may deliver a message more than once. That is harmless here: indexing the same version
 * again changes nothing.
 */
@Component
class DocumentSubmittedListener {

    private final DocumentIndexer indexer;

    DocumentSubmittedListener(DocumentIndexer indexer) {
        this.indexer = indexer;
    }

    /** The message type comes from this setting, never from a class name sent by the producer. */
    @KafkaListener(
            topics = KnowledgeTopics.DOCUMENTS,
            properties =
                    "spring.json.value.default.type=io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka.DocumentSubmitted")
    void onSubmitted(DocumentSubmitted message) {
        indexer.index(message.toDocument());
    }
}
