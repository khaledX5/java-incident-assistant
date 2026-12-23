-- Meaning alone misses exact tokens such as error codes and setting names, so chunks can also be
-- found by their words. Title and section are included because they often name the problem.
ALTER TABLE knowledge_chunk ADD COLUMN words tsvector;

UPDATE knowledge_chunk c
SET words = to_tsvector('english', concat_ws(' ', d.title, c.section, c.content))
FROM knowledge_document d
WHERE d.id = c.document_id;

ALTER TABLE knowledge_chunk ALTER COLUMN words SET NOT NULL;

CREATE INDEX knowledge_chunk_words_idx ON knowledge_chunk USING gin (words);
