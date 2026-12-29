-- From when an amendment is valid. Null for one without a date: it is valid from the start, and every dated
-- one is newer.
ALTER TABLE knowledge_document ADD COLUMN effective_from timestamptz;
