-- V4: Add connection type and port to nas_connections for WebDAV support

ALTER TABLE nas_connections ADD COLUMN IF NOT EXISTS type VARCHAR(10) NOT NULL DEFAULT 'SMB';
ALTER TABLE nas_connections ADD COLUMN IF NOT EXISTS port INTEGER;
