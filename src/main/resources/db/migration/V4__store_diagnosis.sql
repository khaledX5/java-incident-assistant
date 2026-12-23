-- Read and written as a whole and never searched, so it is one document instead of more tables.
ALTER TABLE incident ADD COLUMN diagnosis jsonb;
