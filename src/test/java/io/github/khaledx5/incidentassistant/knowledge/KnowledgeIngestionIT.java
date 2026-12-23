package io.github.khaledx5.incidentassistant.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import io.github.khaledx5.incidentassistant.IntegrationTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The whole path of a document: HTTP request, Kafka, chunking, embedding and PostgreSQL. */
@IntegrationTest
class KnowledgeIngestionIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void turnsASubmittedRunbookIntoChunksWithEmbeddings() {
        submit("ingestion-runbook", "# Database is full\\nCheck the volume.\\n## Fix\\nDelete old WAL files.");

        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(chunksOf("ingestion-runbook"))
                        .extracting(StoredChunk::content, StoredChunk::dimensions)
                        .containsExactly(tuple("Check the volume.", 384), tuple("Delete old WAL files.", 384)));
        assertThat(chunksOf("ingestion-runbook").getLast().section()).contains("Database is full", "Fix");
    }

    @Test
    void replacesTheChunksWhenARunbookIsSubmittedAgain() {
        submit("ingestion-update", "# Fix\\nRestart it.\\n# Check\\nLook at the logs.");
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(chunksOf("ingestion-update")).hasSize(2));

        submit("ingestion-update", "# Fix\\nRoll back.");

        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(chunksOf("ingestion-update"))
                        .extracting(StoredChunk::content)
                        .containsExactly("Roll back."));
    }

    private void submit(String id, String content) {
        String body = """
                {"type": "RUNBOOK", "title": "Title", "service": "checkout", "content": "%s"}
                """.formatted(content);
        assertThat(mvc.put()
                        .uri("/api/v1/documents/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .hasStatus(HttpStatus.ACCEPTED);
    }

    private List<StoredChunk> chunksOf(String documentId) {
        return jdbc.sql("""
                        SELECT section, content, vector_dims(embedding) AS dimensions
                        FROM knowledge_chunk WHERE document_id = ? ORDER BY position
                        """).param(documentId).query(StoredChunk.class).list();
    }

    private record StoredChunk(String section, String content, int dimensions) {}
}
