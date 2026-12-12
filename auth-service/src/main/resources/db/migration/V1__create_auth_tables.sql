-- SmartBill auth-service schema (MySQL 8). UTC everywhere; IDs are UUIDv7 strings.

CREATE TABLE auth_users (
    id                    CHAR(36)     NOT NULL,
    tenant_id             VARCHAR(64)  NULL,
    email                 VARCHAR(254) NOT NULL,
    phone                 VARCHAR(16)  NULL,
    full_name             VARCHAR(120) NOT NULL,
    password_hash         VARCHAR(255) NOT NULL,
    status                VARCHAR(16)  NOT NULL,
    email_verified        BOOLEAN      NOT NULL,
    failed_login_attempts INT          NOT NULL,
    locked_until          DATETIME(6)  NULL,
    last_login_at         DATETIME(6)  NULL,
    password_changed_at   DATETIME(6)  NOT NULL,
    created_at            DATETIME(6)  NOT NULL,
    updated_at            DATETIME(6)  NOT NULL,
    created_by            VARCHAR(64)  NULL,
    updated_by            VARCHAR(64)  NULL,
    version               BIGINT       NOT NULL,
    CONSTRAINT pk_auth_users PRIMARY KEY (id),
    CONSTRAINT uk_auth_users_email UNIQUE (email)
);
CREATE INDEX ix_auth_users_tenant ON auth_users (tenant_id);

CREATE TABLE auth_user_roles (
    user_id CHAR(36)    NOT NULL,
    role    VARCHAR(32) NOT NULL,
    CONSTRAINT pk_auth_user_roles PRIMARY KEY (user_id, role),
    CONSTRAINT fk_auth_user_roles_user FOREIGN KEY (user_id) REFERENCES auth_users (id) ON DELETE CASCADE
);

CREATE TABLE auth_user_shops (
    user_id CHAR(36)    NOT NULL,
    shop_id VARCHAR(64) NOT NULL,
    CONSTRAINT pk_auth_user_shops PRIMARY KEY (user_id, shop_id),
    CONSTRAINT fk_auth_user_shops_user FOREIGN KEY (user_id) REFERENCES auth_users (id) ON DELETE CASCADE
);

CREATE TABLE auth_refresh_tokens (
    id                CHAR(36)     NOT NULL,
    user_id           CHAR(36)     NOT NULL,
    family_id         CHAR(36)     NOT NULL,
    token_hash        CHAR(64)     NOT NULL,
    remember_me       BOOLEAN      NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    expires_at        DATETIME(6)  NOT NULL,
    family_expires_at DATETIME(6)  NOT NULL,
    revoked_at        DATETIME(6)  NULL,
    revoke_reason     VARCHAR(32)  NULL,
    replaced_by       CHAR(36)     NULL,
    created_ip        VARCHAR(45)  NULL,
    user_agent        VARCHAR(255) NULL,
    CONSTRAINT pk_auth_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT uk_auth_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_auth_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES auth_users (id) ON DELETE CASCADE
);
CREATE INDEX ix_auth_refresh_tokens_family ON auth_refresh_tokens (family_id);
CREATE INDEX ix_auth_refresh_tokens_user ON auth_refresh_tokens (user_id, revoked_at);
CREATE INDEX ix_auth_refresh_tokens_expiry ON auth_refresh_tokens (expires_at);

CREATE TABLE auth_password_reset_challenges (
    id                     CHAR(36)    NOT NULL,
    user_id                CHAR(36)    NOT NULL,
    otp_hash               CHAR(64)    NOT NULL,
    otp_expires_at         DATETIME(6) NOT NULL,
    attempts               INT         NOT NULL,
    verified_at            DATETIME(6) NULL,
    reset_token_hash       CHAR(64)    NULL,
    reset_token_expires_at DATETIME(6) NULL,
    consumed_at            DATETIME(6) NULL,
    created_at             DATETIME(6) NOT NULL,
    requested_ip           VARCHAR(45) NULL,
    CONSTRAINT pk_auth_password_reset_challenges PRIMARY KEY (id),
    CONSTRAINT uk_auth_password_reset_token UNIQUE (reset_token_hash),
    CONSTRAINT fk_auth_password_reset_user FOREIGN KEY (user_id) REFERENCES auth_users (id) ON DELETE CASCADE
);
CREATE INDEX ix_auth_password_reset_user ON auth_password_reset_challenges (user_id, consumed_at);

-- Transactional outbox (same DDL as common-library db/smartbill-common/outbox_events.sql).
CREATE TABLE outbox_events (
    id             CHAR(36)      NOT NULL,
    aggregate_type VARCHAR(64)   NOT NULL,
    aggregate_id   VARCHAR(64)   NOT NULL,
    event_type     VARCHAR(128)  NOT NULL,
    topic          VARCHAR(249)  NOT NULL,
    message_key    VARCHAR(255)  NOT NULL,
    tenant_id      VARCHAR(64)   NULL,
    correlation_id VARCHAR(64)   NULL,
    payload        MEDIUMTEXT    NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    attempts       INT           NOT NULL,
    last_error     VARCHAR(1000) NULL,
    created_at     DATETIME(6)   NOT NULL,
    available_at   DATETIME(6)   NOT NULL,
    published_at   DATETIME(6)   NULL,
    CONSTRAINT pk_outbox_events PRIMARY KEY (id)
);
CREATE INDEX ix_outbox_events_pending ON outbox_events (status, available_at, created_at);
