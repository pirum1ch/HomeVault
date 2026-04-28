-- V2: NAS connection management — supports multiple named SMB connections with one active at a time

CREATE TABLE IF NOT EXISTS nas_connections (
    id          VARCHAR(36)   NOT NULL PRIMARY KEY,
    name        VARCHAR(100)  NOT NULL UNIQUE,
    host        VARCHAR(255)  NOT NULL,
    share       VARCHAR(255)  NOT NULL,
    username    VARCHAR(100),
    password    VARCHAR(255),
    path        VARCHAR(512),
    active      BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP     NOT NULL,
    updated_at  TIMESTAMP     NOT NULL
);
