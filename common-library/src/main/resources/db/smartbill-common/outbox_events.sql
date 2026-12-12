-- Transactional outbox table used by com.smartbill.common.outbox (MySQL 8).
-- Copy this DDL into the service's own Flyway migration when enabling smartbill.outbox.enabled.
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
