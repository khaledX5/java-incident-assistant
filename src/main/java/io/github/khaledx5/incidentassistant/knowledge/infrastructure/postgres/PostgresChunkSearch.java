package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import io.github.khaledx5.incidentassistant.knowledge.application.ChunkSearch;
import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import java.time.Instant;
import java.time.ZoneOffset;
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
                   d.amends IS NOT NULL AS amendment, false AS contested,
                   1 - (c.embedding <=> :embedding::vector) AS similarity,
                   1 - (c.embedding <=> :embedding::vector) AS score
            FROM knowledge_chunk c
            JOIN knowledge_document d ON d.id = c.document_id
            WHERE (:service::text IS NULL OR d.service = :service)
              AND (d.effective_from IS NULL OR d.effective_from <= :at)
            ORDER BY c.embedding <=> :embedding::vector, c.id
            LIMIT :limit
            """;

    /** PostgreSQL joins the words of a plain text with AND. An alert needs OR. */
    private static final String BY_WORDS = """
            WITH query AS (
                SELECT replace(plainto_tsquery('english', :text)::text, ' & ', ' | ')::tsquery AS words
            )
            SELECT c.id, c.document_id, d.title, c.section, c.content AS text,
                   d.amends IS NOT NULL AS amendment, false AS contested,
                   1 - (c.embedding <=> :embedding::vector) AS similarity,
                   ts_rank(c.words, query.words) AS score
            FROM query
            JOIN knowledge_chunk c ON c.words @@ query.words
            JOIN knowledge_document d ON d.id = c.document_id
            WHERE (:service::text IS NULL OR d.service = :service)
              AND (d.effective_from IS NULL OR d.effective_from <= :at)
            ORDER BY score DESC, c.id
            LIMIT :limit
            """;

    /**
     * What is kept when there are too many chunks: of each document the closest one, because an amendment that
     * is left out without a trace would make the text it corrects look valid. Then the new sections, because
     * what they replace is already gone, and those that two amendments write differently, because the engineer is
     * told about both.
     *
     * <p>Two sections are the same when all their headings are, see {@code Chunk.section()}. A heading above
     * everything in the original, or in the amendments while there is no original, is its title:
     * text below it is an introduction and does not replace the rest.
     *
     * <p>{@code valid_from} is null for the original, so it never equals or precedes that of an amendment.
     */
    private static final String DOCUMENT_OF = """
            WITH family AS (
                SELECT d.id, d.title, d.amends IS NOT NULL AS amendment,
                       CASE WHEN d.amends IS NOT NULL THEN coalesce(d.effective_from, '-infinity') END AS valid_from
                FROM knowledge_document found
                JOIN knowledge_document d ON coalesce(found.amends, found.id) IN (d.id, d.amends)
                WHERE found.id = :documentId AND (d.effective_from IS NULL OR d.effective_from <= :at)
            ), chunk AS (
                SELECT c.id, c.document_id, f.title, c.section, c.content AS text, f.amendment, f.valid_from,
                       c.position, lower(c.section) || ' > ' AS path,
                       1 - (c.embedding <=> :embedding::vector) AS similarity
                FROM knowledge_chunk c
                JOIN family f ON f.id = c.document_id
            ), outline AS (
                SELECT path
                FROM chunk
                WHERE section <> '' AND (NOT amendment OR NOT EXISTS (
                    SELECT 1 FROM chunk WHERE NOT amendment AND section <> ''
                ))
            ), passage AS (
                SELECT c.*,
                       EXISTS (SELECT 1 FROM outline o WHERE starts_with(o.path, c.path) AND o.path <> c.path)
                       AND NOT EXISTS (SELECT 1 FROM outline o WHERE NOT starts_with(o.path, c.path)) AS is_title
                FROM chunk c
            ), replacement AS (
                SELECT newer.id AS new_id, old.id AS old_id, old.similarity
                FROM passage newer
                JOIN passage old ON newer.amendment AND (NOT old.amendment OR old.valid_from < newer.valid_from)
                                AND newer.section <> '' AND starts_with(old.path, newer.path)
                                AND (old.path = newer.path OR NOT newer.is_title)
            ), valid AS (
                SELECT p.id, p.document_id, p.title, p.section, p.text, p.amendment, p.valid_from, p.position,
                       p.path, p.is_title,
                       replaced.similarity IS NOT NULL AS replaces,
                       greatest(p.similarity, replaced.similarity) AS similarity
                FROM passage p
                LEFT JOIN (
                    SELECT new_id, max(similarity) AS similarity FROM replacement GROUP BY new_id
                ) replaced ON replaced.new_id = p.id
                WHERE p.id NOT IN (SELECT old_id FROM replacement)
            ), ranked AS (
                SELECT v.*, row_number() OVER (PARTITION BY document_id ORDER BY similarity DESC, id) AS place,
                       EXISTS (
                           SELECT 1
                           FROM valid other
                           WHERE other.document_id <> v.document_id AND other.valid_from = v.valid_from
                             AND other.section <> '' AND v.section <> ''
                             AND (starts_with(other.path, v.path) AND NOT v.is_title
                                  OR starts_with(v.path, other.path) AND NOT other.is_title)
                       ) AS contested
                FROM valid v
            ), kept AS (
                SELECT * FROM ranked
                ORDER BY id = :chunkId DESC, place = 1 DESC, (replaces OR contested) DESC, similarity DESC, id
                LIMIT :limit
            )
            SELECT id, document_id, title, section, text, amendment, contested, similarity, similarity AS score
            FROM kept
            ORDER BY amendment, valid_from, document_id, position
            """;

    private static final String CLOSEST_ELSEWHERE = """
            SELECT c.id, c.document_id, d.title, c.section, c.content AS text,
                   d.amends IS NOT NULL AS amendment, false AS contested,
                   1 - (c.embedding <=> :embedding::vector) AS similarity,
                   1 - (c.embedding <=> :embedding::vector) AS score
            FROM knowledge_chunk c
            JOIN knowledge_document d ON d.id = c.document_id
            WHERE NOT EXISTS (
                SELECT 1
                FROM knowledge_document found
                WHERE found.id = :documentId AND coalesce(found.amends, found.id) IN (d.id, d.amends)
            ) AND (d.effective_from IS NULL OR d.effective_from <= :at)
            ORDER BY c.embedding <=> :embedding::vector, c.id
            LIMIT 1
            """;

    private final JdbcClient jdbc;

    PostgresChunkSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<FoundChunk> byMeaning(float[] embedding, Optional<String> service, int limit, Instant at) {
        return jdbc.sql(BY_MEANING)
                .param("embedding", Arrays.toString(embedding))
                .param("service", service.orElse(null))
                .param("limit", limit)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(FoundChunk.class)
                .list();
    }

    @Override
    public List<FoundChunk> byWords(String text, float[] embedding, Optional<String> service, int limit, Instant at) {
        return jdbc.sql(BY_WORDS)
                .param("text", text)
                .param("embedding", Arrays.toString(embedding))
                .param("service", service.orElse(null))
                .param("limit", limit)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(FoundChunk.class)
                .list();
    }

    @Override
    public List<FoundChunk> documentOf(FoundChunk chunk, float[] embedding, int limit, Instant at) {
        return jdbc.sql(DOCUMENT_OF)
                .param("documentId", chunk.documentId())
                .param("chunkId", chunk.id())
                .param("embedding", Arrays.toString(embedding))
                .param("limit", limit)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(FoundChunk.class)
                .list();
    }

    @Override
    public Optional<FoundChunk> closestElsewhere(String documentId, float[] embedding, Instant at) {
        return jdbc.sql(CLOSEST_ELSEWHERE)
                .param("documentId", documentId)
                .param("embedding", Arrays.toString(embedding))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(FoundChunk.class)
                .optional();
    }
}
