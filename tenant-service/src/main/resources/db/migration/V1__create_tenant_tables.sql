-- SmartBill tenant-service schema (MySQL 8). UTC everywhere; IDs are UUIDv7 strings.

CREATE TABLE tenants (
    id                      CHAR(36)     NOT NULL,
    owner_user_id           CHAR(36)     NOT NULL,
    business_name           VARCHAR(150) NOT NULL,
    legal_name              VARCHAR(150) NULL,
    gstin                   VARCHAR(15)  NULL,
    pan                     VARCHAR(10)  NULL,
    phone                   VARCHAR(16)  NULL,
    email                   VARCHAR(254) NULL,
    website                 VARCHAR(255) NULL,
    address                 VARCHAR(500) NULL,
    city                    VARCHAR(100) NULL,
    state                   VARCHAR(100) NULL,
    state_code              VARCHAR(2)   NULL,
    pincode                 VARCHAR(6)   NULL,
    logo_data_url           MEDIUMTEXT   NULL,
    status                  VARCHAR(16)  NOT NULL,
    onboarding_status       VARCHAR(16)  NOT NULL,
    onboarding_completed_at DATETIME(6)  NULL,
    created_at              DATETIME(6)  NOT NULL,
    updated_at              DATETIME(6)  NOT NULL,
    created_by              VARCHAR(64)  NULL,
    updated_by              VARCHAR(64)  NULL,
    version                 BIGINT       NOT NULL,
    CONSTRAINT pk_tenants PRIMARY KEY (id)
);
CREATE INDEX ix_tenants_owner ON tenants (owner_user_id);

CREATE TABLE shops (
    id           CHAR(36)     NOT NULL,
    tenant_id    VARCHAR(64)  NOT NULL,
    name         VARCHAR(150) NOT NULL,
    code         VARCHAR(20)  NOT NULL,
    gstin        VARCHAR(15)  NULL,
    phone        VARCHAR(16)  NULL,
    email        VARCHAR(254) NULL,
    address      VARCHAR(500) NULL,
    city         VARCHAR(100) NULL,
    state        VARCHAR(100) NULL,
    state_code   VARCHAR(2)   NULL,
    pincode      VARCHAR(6)   NULL,
    manager_name VARCHAR(120) NULL,
    is_primary   BOOLEAN      NOT NULL,
    active       BOOLEAN      NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL,
    CONSTRAINT pk_shops PRIMARY KEY (id),
    CONSTRAINT uk_shops_tenant_code UNIQUE (tenant_id, code)
);
CREATE INDEX ix_shops_tenant_active ON shops (tenant_id, active);

CREATE TABLE tenant_settings (
    id            CHAR(36)    NOT NULL,
    tenant_id     VARCHAR(64) NOT NULL,
    setting_key   VARCHAR(40) NOT NULL,
    setting_value MEDIUMTEXT  NOT NULL,
    created_at    DATETIME(6) NOT NULL,
    updated_at    DATETIME(6) NOT NULL,
    created_by    VARCHAR(64) NULL,
    updated_by    VARCHAR(64) NULL,
    version       BIGINT      NOT NULL,
    CONSTRAINT pk_tenant_settings PRIMARY KEY (id),
    CONSTRAINT uk_tenant_settings_key UNIQUE (tenant_id, setting_key)
);

-- Transactional outbox and idempotent-consumer markers (common-library db/smartbill-common/*.sql).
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
CREATE TABLE processed_events (
    id           VARCHAR(140) NOT NULL,
    consumer     VARCHAR(100) NOT NULL,
    event_id     CHAR(36)     NOT NULL,
    event_type   VARCHAR(128) NOT NULL,
    processed_at DATETIME(6)  NOT NULL,
    CONSTRAINT pk_processed_events PRIMARY KEY (id)
);
CREATE INDEX ix_processed_events_processed_at ON processed_events (processed_at);
