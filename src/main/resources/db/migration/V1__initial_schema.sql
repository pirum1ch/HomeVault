-- V1: Baseline schema (existing tables created by Hibernate on first deploy)
-- On an existing production database, Flyway will baseline here and only run V2+.
-- On a fresh database, this creates the initial schema.

CREATE TABLE IF NOT EXISTS users (
    id          VARCHAR(36)  NOT NULL PRIMARY KEY,
    name        VARCHAR(255) NOT NULL,
    username    VARCHAR(100) NOT NULL UNIQUE,
    password    VARCHAR(255) NOT NULL,
    role        VARCHAR(20)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_username ON users (username);

CREATE TABLE IF NOT EXISTS file_metadata (
    id               VARCHAR(36)   NOT NULL PRIMARY KEY,
    original_name    VARCHAR(512)  NOT NULL,
    size             BIGINT        NOT NULL,
    mime_type        VARCHAR(255),
    status           VARCHAR(50)   NOT NULL,
    nas_path         TEXT,
    buffer_path      TEXT          NOT NULL,
    checksum_sha256  VARCHAR(64)   NOT NULL,
    owner_username   VARCHAR(100),
    created_at       TIMESTAMP     NOT NULL,
    last_attempt_at  TIMESTAMP,
    retry_count      INTEGER       NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_status     ON file_metadata (status);
CREATE INDEX IF NOT EXISTS idx_created_at ON file_metadata (created_at);
