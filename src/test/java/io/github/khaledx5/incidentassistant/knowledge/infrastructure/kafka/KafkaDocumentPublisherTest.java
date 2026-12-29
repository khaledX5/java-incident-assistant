package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentNotQueuedException;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import io.github.khaledx5.incidentassistant.messaging.ConfirmedSender;
import io.github.khaledx5.incidentassistant.messaging.MessageNotSentException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class KafkaDocumentPublisherTest {

    private static final KnowledgeDocument DOCUMENT =
            new KnowledgeDocument("database-full", DocumentType.RUNBOOK, "Database is full", "checkout", "# Fix");

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");

    private final ConfirmedSender sender = mock();
    private final KafkaDocumentPublisher publisher =
            new KafkaDocumentPublisher(sender, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void sendsTheDocumentKeyedByItsIdWithTheCurrentTime() {
        publisher.publish(DOCUMENT);

        verify(sender).send("knowledge.documents", "database-full", DocumentSubmitted.from(DOCUMENT, NOW));
    }

    @Test
    void reportsADocumentTheBrokerDidNotConfirm() {
        willThrow(new MessageNotSentException("knowledge.documents", "database-full", null))
                .given(sender)
                .send("knowledge.documents", "database-full", DocumentSubmitted.from(DOCUMENT, NOW));

        assertThatExceptionOfType(DocumentNotQueuedException.class).isThrownBy(() -> publisher.publish(DOCUMENT));
    }
}
