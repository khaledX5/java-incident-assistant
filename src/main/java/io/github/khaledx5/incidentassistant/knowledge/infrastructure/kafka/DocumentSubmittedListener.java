package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import java.time.Instant;
import java.util.Objects;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Indexes submitted documents.
 *
 * <p>Kafka may deliver a message more than once. That is harmless here: indexing the same version
 * again changes nothing, and an older version never replaces a newer one.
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
    void onSubmitted(@Payload DocumentSubmitted message, @Header(KafkaHeaders.RECEIVED_TIMESTAMP) long sentAtMillis) {
        Instant sentAt = Instant.ofEpochMilli(sentAtMillis);
        indexer.index(message.toDocument(), Objects.requireNonNullElse(message.submittedAt(), sentAt));
    }
}
