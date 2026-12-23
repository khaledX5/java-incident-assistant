package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentNotQueuedException;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentPublisher;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.stereotype.Component;

/**
 * Kafka adapter for {@link DocumentPublisher}.
 *
 * <p>The document id is the key, so versions of one document stay in order. The send is awaited:
 * the client only hears "accepted" once the document is on the broker.
 */
@Component
class KafkaDocumentPublisher implements DocumentPublisher {

    private final KafkaOperations<String, Object> kafka;
    private final Duration sendTimeout;

    KafkaDocumentPublisher(KafkaOperations<String, Object> kafka, KnowledgeKafkaProperties properties) {
        this.kafka = kafka;
        this.sendTimeout = properties.sendTimeout();
    }

    @Override
    public void publish(KnowledgeDocument document) {
        try {
            kafka.send(KnowledgeTopics.DOCUMENTS, document.id(), DocumentSubmitted.from(document))
                    .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DocumentNotQueuedException(document.id(), ex);
        } catch (ExecutionException | TimeoutException | KafkaException ex) {
            throw new DocumentNotQueuedException(document.id(), ex);
        }
    }
}
