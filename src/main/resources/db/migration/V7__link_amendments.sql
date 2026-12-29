-- The document that this one changes. Not a foreign key: documents are indexed as they arrive, and an
-- amendment may arrive before its base document.
ALTER TABLE knowledge_document ADD COLUMN amends text;
