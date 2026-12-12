-- SmartBill user-service schema (MySQL 8). UTC everywhere; IDs are UUIDv7 strings.

CREATE TABLE staff_members (
    id            CHAR(36)     NOT NULL,
    tenant_id     VARCHAR(64)  NOT NULL,
    full_name     VARCHAR(120) NOT NULL,
    email         VARCHAR(254) NOT NULL,
    phone         VARCHAR(16)  NULL,
    status        VARCHAR(16)  NOT NULL,
    status_reason VARCHAR(255) NULL,
    invited_by    VARCHAR(64)  NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    created_by    VARCHAR(64)  NULL,
    updated_by    VARCHAR(64)  NULL,
    version       BIGINT       NOT NULL,
    CONSTRAINT pk_staff_members PRIMARY KEY (id),
    CONSTRAINT uk_staff_members_tenant_email UNIQUE (tenant_id, email)
);

CREATE TABLE staff_roles (
    staff_id CHAR(36)    NOT NULL,
    role     VARCHAR(32) NOT NULL,
    CONSTRAINT pk_staff_roles PRIMARY KEY (staff_id, role),
    CONSTRAINT fk_staff_roles_staff FOREIGN KEY (staff_id) REFERENCES staff_members (id) ON DELETE CASCADE
);

CREATE TABLE staff_shops (
    staff_id CHAR(36)    NOT NULL,
    shop_id  VARCHAR(64) NOT NULL,
    CONSTRAINT pk_staff_shops PRIMARY KEY (staff_id, shop_id),
    CONSTRAINT fk_staff_shops_staff FOREIGN KEY (staff_id) REFERENCES staff_members (id) ON DELETE CASCADE
);
CREATE INDEX ix_staff_shops_shop ON staff_shops (shop_id);

CREATE TABLE known_shops (
    id         CHAR(36)     NOT NULL,
    tenant_id  VARCHAR(64)  NOT NULL,
    name       VARCHAR(150) NOT NULL,
    code       VARCHAR(20)  NOT NULL,
    is_primary BOOLEAN      NOT NULL,
    active     BOOLEAN      NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL,
    CONSTRAINT pk_known_shops PRIMARY KEY (id)
);
CREATE INDEX ix_known_shops_tenant ON known_shops (tenant_id, active);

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
