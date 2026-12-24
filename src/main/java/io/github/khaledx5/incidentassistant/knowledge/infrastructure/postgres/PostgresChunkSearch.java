package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import io.github.khaledx5.incidentassistant.knowledge.application.ChunkSearch;
import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link ChunkSearch} in PostgreSQL.
 *
 * <p>There is no approximate vector index on purpose. The runbooks of one team are a few thousand
 * chunks, which PostgreSQL compares one by one in milliseconds and without missing any. An HNSW index
 * starts to pay off far above that, and combined with the service filter it can return too few rows.
 */
@Repository
class PostgresChunkSearch implements ChunkSearch {

    private static final String BY_MEANING = """
            SELECT c.id, c.document_id, d.title, c.section, c.content AS text,
                   1 - (c.embedding <=> :embedding::vector) AS similarity,
                   1 - (c.embedding <=> :embedding::vector) AS score
            FROM knowledge_chunk c
            JOIN knowledge_document d ON d.id = c.document_id
            WHERE :service::text IS NULL OR d.service = :service
            ORDER BY c.embedding <=> :embedding::vector, c.id
            LIMIT :limit
            """;

    /** PostgreSQL joins the words of a plain text with AND. An alert needs OR. */
    private static final String BY_WORDS = """
            WITH query AS (
                SELECT replace(plainto_tsquery('english', :text)::text, ' & ', ' | ')::tsquery AS words
            )
            SELECT c.id, c.document_id, d.title, c.section, c.content AS text,
                   1 - (c.embedding <=> :embedding::vector) AS similarity,
                   ts_rank(c.words, query.words) AS score
            FROM query
            JOIN knowledge_chunk c ON c.words @@ query.words
            JOIN knowledge_document d ON d.id = c.document_id
            WHERE :service::text IS NULL OR d.service = :service
            ORDER BY score DESC, c.id
            LIMIT :limit
            """;

    private static final String DOCUMENT_OF = """
            WITH closest AS (
                SELECT id, document_id, position, section, content,
                       1 - (embedding <=> :embedding::vector) AS similarity
                FROM knowledge_chunk
                WHERE document_id = :documentId
                ORDER BY id = :chunkId DESC, embedding <=> :embedding::vector, id
                LIMIT :limit
            )
            SELECT c.id, c.document_id, d.title, c.section, c.content AS text,
                   c.similarity, c.similarity AS score
            FROM closest c
            JOIN knowledge_document d ON d.id = c.document_id
            ORDER BY c.position
            """;

    private final JdbcClient jdbc;

    PostgresChunkSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<FoundChunk> byMeaning(float[] embedding, Optional<String> service, int limit) {
        return jdbc.sql(BY_MEANING)
                .param("embedding", Arrays.toString(embedding))
                .param("service", service.orElse(null))
                .param("limit", limit)
                .query(FoundChunk.class)
                .list();
    }

    @Override
    public List<FoundChunk> byWords(String text, float[] embedding, Optional<String> service, int limit) {
        return jdbc.sql(BY_WORDS)
                .param("text", text)
                .param("embedding", Arrays.toString(embedding))
                .param("service", service.orElse(null))
                .param("limit", limit)
                .query(FoundChunk.class)
                .list();
    }

    @Override
    public List<FoundChunk> documentOf(FoundChunk chunk, float[] embedding, int limit) {
        return jdbc.sql(DOCUMENT_OF)
                .param("documentId", chunk.documentId())
                .param("chunkId", chunk.id())
                .param("embedding", Arrays.toString(embedding))
                .param("limit", limit)
                .query(FoundChunk.class)
                .list();
    }
}
