package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentNotQueuedException;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.support.SendResult;

class KafkaDocumentPublisherTest {

    private static final KnowledgeDocument DOCUMENT =
            new KnowledgeDocument("database-full", DocumentType.RUNBOOK, "Database is full", "checkout", "# Fix");

    private final KafkaOperations<String, Object> kafka = mock();
    private final KafkaDocumentPublisher publisher =
            new KafkaDocumentPublisher(kafka, new KnowledgeKafkaProperties(Duration.ofMillis(50), 1, (short) 1));

    @Test
    void sendsTheDocumentKeyedByItsId() {
        given(kafka.send("knowledge.documents", "database-full", DocumentSubmitted.from(DOCUMENT)))
                .willReturn(CompletableFuture.completedFuture(null));

        assertThatNoException().isThrownBy(() -> publisher.publish(DOCUMENT));
    }

    @Test
    void failsWhenTheBrokerRejectsTheDocument() {
        givenSendReturns(CompletableFuture.failedFuture(new KafkaException("rejected")));

        assertNotQueued();
    }

    @Test
    void failsWhenTheBrokerDoesNotAnswerInTime() {
        givenSendReturns(new CompletableFuture<>());

        assertNotQueued();
    }

    @Test
    void failsWhenTheBrokerIsUnreachable() {
        given(kafka.send(any(), any(), any())).willThrow(new KafkaException("no metadata"));

        assertNotQueued();
    }

    @Test
    void keepsTheInterruptFlag() {
        givenSendReturns(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertNotQueued();
        assertThat(Thread.interrupted()).isTrue();
    }

    private void givenSendReturns(CompletableFuture<SendResult<String, Object>> result) {
        given(kafka.send(eq("knowledge.documents"), any(), any())).willReturn(result);
    }

    private void assertNotQueued() {
        assertThatExceptionOfType(DocumentNotQueuedException.class).isThrownBy(() -> publisher.publish(DOCUMENT));
    }
}
