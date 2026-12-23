package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import io.github.khaledx5.incidentassistant.knowledge.application.EmbeddedChunk;
import io.github.khaledx5.incidentassistant.knowledge.application.KnowledgeStore;
import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link KnowledgeStore} in PostgreSQL, with the embeddings in a pgvector column. */
@Repository
class PostgresKnowledgeStore implements KnowledgeStore {

    private static final String UPSERT_DOCUMENT = """
            INSERT INTO knowledge_document (id, type, title, service, content_hash)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE
            SET type = excluded.type,
                title = excluded.title,
                service = excluded.service,
                content_hash = excluded.content_hash,
                indexed_at = now()
            """;

    private static final String INSERT_CHUNK = """
            INSERT INTO knowledge_chunk (document_id, position, section, content, embedding, words)
            VALUES (?, ?, ?, ?, ?::vector, to_tsvector('english', concat_ws(' ', ?, ?, ?)))
            """;

    private final JdbcTemplate jdbc;

    PostgresKnowledgeStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> contentHashOf(String documentId) {
        return jdbc
                .queryForList("SELECT content_hash FROM knowledge_document WHERE id = ?", String.class, documentId)
                .stream()
                .findFirst();
    }

    @Override
    @Transactional
    public void replace(KnowledgeDocument document, List<EmbeddedChunk> chunks) {
        jdbc.update(
                UPSERT_DOCUMENT,
                document.id(),
                document.type().name(),
                document.title(),
                document.service(),
                document.contentHash());
        jdbc.update("DELETE FROM knowledge_chunk WHERE document_id = ?", document.id());
        jdbc.batchUpdate(
                INSERT_CHUNK,
                chunks.stream().map(embedded -> chunkRow(document, embedded)).toList());
    }

    private static Object[] chunkRow(KnowledgeDocument document, EmbeddedChunk embedded) {
        Chunk chunk = embedded.chunk();
        // "[0.1, 0.2]" is also how pgvector writes a vector.
        String vector = Arrays.toString(embedded.embedding());
        return new Object[] {
            document.id(),
            chunk.position(),
            chunk.section(),
            chunk.text(),
            vector,
            document.title(),
            chunk.section(),
            chunk.text()
        };
    }
}
