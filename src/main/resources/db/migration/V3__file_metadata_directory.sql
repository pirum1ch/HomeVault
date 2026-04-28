-- V3: Add virtual directory field to file_metadata for client-side tree view grouping

ALTER TABLE file_metadata ADD COLUMN IF NOT EXISTS directory VARCHAR(1024);
