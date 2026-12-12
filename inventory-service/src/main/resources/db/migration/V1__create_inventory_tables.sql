-- SmartBill inventory-service schema (MySQL 8). Quantities DECIMAL(14,3); money DECIMAL(12,2); UTC.

CREATE TABLE stock_levels (
    id                CHAR(36)      NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    shop_id           CHAR(36)      NOT NULL,
    product_id        CHAR(36)      NOT NULL,
    on_hand           DECIMAL(14,3) NOT NULL,
    reserved          DECIMAL(14,3) NOT NULL,
    avg_cost          DECIMAL(12,2) NULL,
    last_movement_at  DATETIME(6)   NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL,
    CONSTRAINT pk_stock_levels PRIMARY KEY (id),
    CONSTRAINT uk_stock_levels UNIQUE (tenant_id, shop_id, product_id),
    CONSTRAINT ck_stock_levels_non_negative CHECK (on_hand >= 0 AND reserved >= 0 AND reserved <= on_hand)
);
CREATE INDEX ix_stock_levels_product ON stock_levels (tenant_id, product_id);

CREATE TABLE stock_batches (
    id                CHAR(36)      NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    shop_id           CHAR(36)      NOT NULL,
    product_id        CHAR(36)      NOT NULL,
    batch_no          VARCHAR(50)   NOT NULL,
    expiry_date       DATE          NULL,
    quantity          DECIMAL(14,3) NOT NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL,
    CONSTRAINT pk_stock_batches PRIMARY KEY (id),
    CONSTRAINT uk_stock_batches UNIQUE (tenant_id, shop_id, product_id, batch_no),
    CONSTRAINT ck_stock_batches_non_negative CHECK (quantity >= 0)
);
CREATE INDEX ix_stock_batches_expiry ON stock_batches (tenant_id, expiry_date);

CREATE TABLE stock_movements (
    id                CHAR(36)      NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    shop_id           CHAR(36)      NOT NULL,
    product_id        CHAR(36)      NOT NULL,
    movement_type     VARCHAR(20)   NOT NULL,
    quantity_change   DECIMAL(14,3) NOT NULL,
    balance_after     DECIMAL(14,3) NOT NULL,
    batch_no          VARCHAR(50)   NULL,
    expiry_date       DATE          NULL,
    unit_cost         DECIMAL(12,2) NULL,
    reference_type    VARCHAR(32)   NULL,
    reference_id      VARCHAR(100)  NULL,
    reason            VARCHAR(32)   NULL,
    note              VARCHAR(500)  NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL,
    CONSTRAINT pk_stock_movements PRIMARY KEY (id)
);
CREATE INDEX ix_stock_movements_shop_product ON stock_movements (tenant_id, shop_id, product_id, created_at);
CREATE INDEX ix_stock_movements_reference ON stock_movements (tenant_id, reference_type, reference_id);
CREATE INDEX ix_stock_movements_type ON stock_movements (tenant_id, movement_type, created_at);

CREATE TABLE stock_transfers (
    id                CHAR(36)      NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    from_shop_id      CHAR(36)      NOT NULL,
    to_shop_id        CHAR(36)      NOT NULL,
    status            VARCHAR(16)   NOT NULL,
    note              VARCHAR(500)  NULL,
    dispatched_at     DATETIME(6)   NULL,
    received_at       DATETIME(6)   NULL,
    cancelled_at      DATETIME(6)   NULL,
    cancel_reason     VARCHAR(255)  NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL,
    CONSTRAINT pk_stock_transfers PRIMARY KEY (id)
);
CREATE INDEX ix_stock_transfers_status ON stock_transfers (tenant_id, status);

CREATE TABLE stock_transfer_items (
    transfer_id       CHAR(36)      NOT NULL,
    line_no           INT           NOT NULL,
    product_id        CHAR(36)      NOT NULL,
    quantity          DECIMAL(14,3) NOT NULL,
    received_quantity DECIMAL(14,3) NULL,
    CONSTRAINT pk_stock_transfer_items PRIMARY KEY (transfer_id, line_no),
    CONSTRAINT fk_stock_transfer_items FOREIGN KEY (transfer_id) REFERENCES stock_transfers (id) ON DELETE CASCADE
);

CREATE TABLE stock_reservations (
    id                CHAR(36)      NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    reservation_key   VARCHAR(100)  NOT NULL,
    shop_id           CHAR(36)      NOT NULL,
    status            VARCHAR(16)   NOT NULL,
    expires_at        DATETIME(6)   NOT NULL,
    closed_at         DATETIME(6)   NULL,
    close_reason      VARCHAR(255)  NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL,
    CONSTRAINT pk_stock_reservations PRIMARY KEY (id),
    CONSTRAINT uk_stock_reservations_key UNIQUE (tenant_id, reservation_key)
);
CREATE INDEX ix_stock_reservations_expiry ON stock_reservations (status, expires_at);

CREATE TABLE stock_reservation_items (
    reservation_id    CHAR(36)      NOT NULL,
    line_no           INT           NOT NULL,
    product_id        CHAR(36)      NOT NULL,
    quantity          DECIMAL(14,3) NOT NULL,
    received_quantity DECIMAL(14,3) NULL,
    CONSTRAINT pk_stock_reservation_items PRIMARY KEY (reservation_id, line_no),
    CONSTRAINT fk_stock_reservation_items FOREIGN KEY (reservation_id) REFERENCES stock_reservations (id) ON DELETE CASCADE
);

CREATE TABLE product_info (
    id                CHAR(36)      NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    sku               VARCHAR(64)   NOT NULL,
    name              VARCHAR(200)  NOT NULL,
    unit_code         VARCHAR(10)   NULL,
    allow_decimal     BOOLEAN       NOT NULL,
    track_inventory   BOOLEAN       NOT NULL,
    reorder_level     DECIMAL(14,3) NULL,
    status            VARCHAR(16)   NOT NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL,
    CONSTRAINT pk_product_info PRIMARY KEY (id)
);

CREATE TABLE shop_info (
    id                CHAR(36)      NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    name              VARCHAR(150)  NOT NULL,
    code              VARCHAR(20)   NOT NULL,
    active            BOOLEAN       NOT NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL,
    CONSTRAINT pk_shop_info PRIMARY KEY (id)
);

-- Outbox, idempotent-consumer markers and Idempotency-Key records (common-library db/smartbill-common/*.sql).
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
