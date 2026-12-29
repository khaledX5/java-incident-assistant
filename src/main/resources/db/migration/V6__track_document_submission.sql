-- When the stored version was submitted, so that an older one that arrives late cannot replace it.
-- For documents from before this change the time is not known: whatever is submitted next is newer.
ALTER TABLE knowledge_document ADD COLUMN submitted_at timestamptz NOT NULL DEFAULT 'epoch';
ALTER TABLE knowledge_document ALTER COLUMN submitted_at DROP DEFAULT;
