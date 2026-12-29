package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import io.github.khaledx5.incidentassistant.knowledge.application.EmbeddedChunk;
import io.github.khaledx5.incidentassistant.knowledge.application.KnowledgeStore;
import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link KnowledgeStore} in PostgreSQL, with the embeddings in a pgvector column. */
@Repository
class PostgresKnowledgeStore implements KnowledgeStore {

    private static final String CONFIRM_DOCUMENT = """
            UPDATE knowledge_document
            SET submitted_at = greatest(submitted_at, ?)
            WHERE id = ? AND content_hash = ?
            """;

    /**
     * The time is compared in the same statement that writes. Reading it first would let two consumers both
     * see an old version and the slower one overwrite the newer text.
     */
    private static final String UPSERT_DOCUMENT = """
            INSERT INTO knowledge_document (id, type, title, service, content_hash, amends, effective_from, submitted_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE
            SET type = excluded.type,
                title = excluded.title,
                service = excluded.service,
                content_hash = excluded.content_hash,
                amends = excluded.amends,
                effective_from = excluded.effective_from,
                submitted_at = excluded.submitted_at,
                indexed_at = now()
            WHERE knowledge_document.submitted_at <= excluded.submitted_at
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
    public boolean confirmUnchanged(KnowledgeDocument document, Instant submittedAt) {
        return jdbc.update(CONFIRM_DOCUMENT, Timestamp.from(submittedAt), document.id(), document.contentHash()) > 0;
    }

    @Override
    @Transactional
    public boolean replace(KnowledgeDocument document, Instant submittedAt, List<EmbeddedChunk> chunks) {
        int stored = jdbc.update(
                UPSERT_DOCUMENT,
                document.id(),
                document.type().name(),
                document.title(),
                document.service(),
                document.contentHash(),
                document.amends().orElse(null),
                document.effectiveFrom().map(Timestamp::from).orElse(null),
                Timestamp.from(submittedAt));
        if (stored == 0) {
            return false;
        }
        jdbc.update("DELETE FROM knowledge_chunk WHERE document_id = ?", document.id());
        jdbc.batchUpdate(
                INSERT_CHUNK,
                chunks.stream().map(embedded -> chunkRow(document, embedded)).toList());
        return true;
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
