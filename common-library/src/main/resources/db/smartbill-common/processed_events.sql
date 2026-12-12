-- Idempotent-consumer markers used by com.smartbill.common.messaging (MySQL 8).
-- Copy this DDL into the service's own Flyway migration when enabling smartbill.messaging.enabled.
CREATE TABLE processed_events (
    id           VARCHAR(140) NOT NULL,
    consumer     VARCHAR(100) NOT NULL,
    event_id     CHAR(36)     NOT NULL,
    event_type   VARCHAR(128) NOT NULL,
    processed_at DATETIME(6)  NOT NULL,
    CONSTRAINT pk_processed_events PRIMARY KEY (id)
);
CREATE INDEX ix_processed_events_processed_at ON processed_events (processed_at);
