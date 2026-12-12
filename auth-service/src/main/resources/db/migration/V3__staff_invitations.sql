-- Phase 4: staff invitations created from user-service events, and idempotent-consumer markers.

ALTER TABLE auth_users ADD COLUMN password_set BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE auth_invitations (
    id          CHAR(36)    NOT NULL,
    user_id     CHAR(36)    NOT NULL,
    token_hash  CHAR(64)    NOT NULL,
    expires_at  DATETIME(6) NOT NULL,
    accepted_at DATETIME(6) NULL,
    revoked_at  DATETIME(6) NULL,
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT pk_auth_invitations PRIMARY KEY (id),
    CONSTRAINT uk_auth_invitations_token UNIQUE (token_hash),
    CONSTRAINT fk_auth_invitations_user FOREIGN KEY (user_id) REFERENCES auth_users (id) ON DELETE CASCADE
);
CREATE INDEX ix_auth_invitations_user ON auth_invitations (user_id);

CREATE TABLE processed_events (
    id           VARCHAR(140) NOT NULL,
    consumer     VARCHAR(100) NOT NULL,
    event_id     CHAR(36)     NOT NULL,
    event_type   VARCHAR(128) NOT NULL,
    processed_at DATETIME(6)  NOT NULL,
    CONSTRAINT pk_processed_events PRIMARY KEY (id)
);
CREATE INDEX ix_processed_events_processed_at ON processed_events (processed_at);
