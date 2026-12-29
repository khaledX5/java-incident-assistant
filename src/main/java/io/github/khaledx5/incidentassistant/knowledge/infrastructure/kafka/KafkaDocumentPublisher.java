package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentNotQueuedException;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentPublisher;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import io.github.khaledx5.incidentassistant.messaging.ConfirmedSender;
import io.github.khaledx5.incidentassistant.messaging.MessageNotSentException;
import java.time.Clock;
import org.springframework.stereotype.Component;

/**
 * Kafka adapter for {@link DocumentPublisher}.
 *
 * <p>The document id is the key, so versions of one document stay in order. The client only hears
 * "accepted" once the document is on the broker.
 */
@Component
class KafkaDocumentPublisher implements DocumentPublisher {

    private final ConfirmedSender sender;
    private final Clock clock;

    KafkaDocumentPublisher(ConfirmedSender sender, Clock clock) {
        this.sender = sender;
        this.clock = clock;
    }

    @Override
    public void publish(KnowledgeDocument document) {
        try {
            sender.send(KnowledgeTopics.DOCUMENTS, document.id(), DocumentSubmitted.from(document, clock.instant()));
        } catch (MessageNotSentException ex) {
            throw new DocumentNotQueuedException(document.id(), ex);
        }
    }
}
