-- V5: Allow null share on nas_connections to support WebDAV connections (which have no share)

ALTER TABLE nas_connections ALTER COLUMN share DROP NOT NULL;
