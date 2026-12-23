CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE knowledge_document (
    id           text        PRIMARY KEY,
    type         text        NOT NULL,
    title        text        NOT NULL,
    service      text        NOT NULL,
    content_hash text        NOT NULL,
    indexed_at   timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE knowledge_chunk (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id text        NOT NULL REFERENCES knowledge_document (id) ON DELETE CASCADE,
    position    integer     NOT NULL,
    section     text        NOT NULL,
    content     text        NOT NULL,
    -- The size is fixed by the embedding model (all-MiniLM-L6-v2). Changing the model means
    -- a new migration and indexing every document again.
    embedding   vector(384) NOT NULL,
    UNIQUE (document_id, position)
);
