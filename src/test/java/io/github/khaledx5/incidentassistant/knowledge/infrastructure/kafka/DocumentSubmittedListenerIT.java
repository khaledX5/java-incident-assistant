package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.khaledx5.incidentassistant.IntegrationTest;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaOperations;

@IntegrationTest
class DocumentSubmittedListenerIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final int PARTITION = 0;

    @Autowired
    private KafkaOperations<String, Object> kafka;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void replacesADocumentWithItsNextVersion() {
        send("listener-versions", "# Fix\nRestart it.");
        send("listener-versions", "# Fix\nRoll back.");

        awaitChunks("listener-versions", "Roll back.");
    }

    @Test
    void indexesARepeatedMessageOnlyOnce() {
        send("listener-repeated", "Restart it.");
        awaitChunks("listener-repeated", "Restart it.");
        List<Long> chunkIds = chunkIds("listener-repeated");

        send("listener-repeated", "Restart it.");
        // One partition is read in order: when the marker is indexed, the repeated message was handled.
        send("listener-marker", "marker");
        awaitChunks("listener-marker", "marker");

        // Indexing again would have replaced the rows and given them new ids.
        assertThat(chunkIds("listener-repeated")).isEqualTo(chunkIds);
    }

    /** Somebody replays the dead-letter topic after the author has already sent a corrected version. */
    @Test
    void keepsTheNewerVersionWhenAnOlderOneArrivesLate() {
        Instant corrected = Instant.now();
        send("listener-late", "Roll back.", corrected);
        send("listener-late", "Restart it.", corrected.minusSeconds(60));
        send("listener-late-marker", "marker");

        awaitChunks("listener-late-marker", "marker");
        awaitChunks("listener-late", "Roll back.");
    }

    @Test
    void datesAMessageWithoutATimeByItsKafkaTimestamp() {
        send("listener-undated", "Restart it.", null);
        send("listener-undated", "Roll back.", null);

        awaitChunks("listener-undated", "Roll back.");
    }

    @Test
    void remembersWhichDocumentAnAmendmentChanges() {
        KnowledgeDocument amendment = new KnowledgeDocument(
                "listener-amendment",
                DocumentType.RUNBOOK,
                "Title",
                "checkout",
                "Roll back.",
                Optional.of("listener-base"),
                Optional.of(Instant.parse("2026-06-01T00:00:00Z")));
        kafka.send(
                        KnowledgeTopics.DOCUMENTS,
                        PARTITION,
                        amendment.id(),
                        DocumentSubmitted.from(amendment, Instant.now()))
                .join();
        awaitChunks("listener-amendment", "Roll back.");

        assertThat(jdbc.sql(
                                "SELECT amends || ' ' || extract(epoch FROM effective_from)::bigint FROM knowledge_document WHERE id = 'listener-amendment'")
                        .query(String.class)
                        .single())
                .isEqualTo(
                        "listener-base " + Instant.parse("2026-06-01T00:00:00Z").getEpochSecond());
    }

    private void send(String id, String content) {
        send(id, content, Instant.now());
    }

    private void send(String id, String content, Instant submittedAt) {
        DocumentSubmitted message =
                new DocumentSubmitted(id, DocumentType.RUNBOOK, "Title", "checkout", content, null, null, submittedAt);
        kafka.send(KnowledgeTopics.DOCUMENTS, PARTITION, id, message).join();
    }

    private void awaitChunks(String documentId, String... texts) {
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(
                                jdbc.sql("SELECT content FROM knowledge_chunk WHERE document_id = ? ORDER BY position")
                                        .param(documentId)
                                        .query(String.class)
                                        .list())
                        .containsExactly(texts));
    }

    private List<Long> chunkIds(String documentId) {
        return jdbc.sql("SELECT id FROM knowledge_chunk WHERE document_id = ? ORDER BY position")
                .param(documentId)
                .query(Long.class)
                .list();
    }
}
