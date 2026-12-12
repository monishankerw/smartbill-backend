-- Idempotency-Key records used by com.smartbill.common.idempotency (MySQL 8).
-- Copy this DDL into the service's own Flyway migration when enabling smartbill.idempotency.enabled.
CREATE TABLE idempotency_keys (
    id             CHAR(36)     NOT NULL,
    tenant_id      VARCHAR(64)  NOT NULL,
    scope          VARCHAR(64)  NOT NULL,
    idem_key       VARCHAR(100) NOT NULL,
    request_hash   CHAR(64)     NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    response_json  MEDIUMTEXT   NULL,
    error_code     VARCHAR(64)  NULL,
    error_message  VARCHAR(500) NULL,
    expires_at     DATETIME(6)  NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    created_by     VARCHAR(64)  NULL,
    updated_by     VARCHAR(64)  NULL,
    version        BIGINT       NOT NULL,
    CONSTRAINT pk_idempotency_keys PRIMARY KEY (id),
    CONSTRAINT uk_idempotency_keys UNIQUE (tenant_id, scope, idem_key)
);
CREATE INDEX ix_idempotency_keys_expires ON idempotency_keys (expires_at);
