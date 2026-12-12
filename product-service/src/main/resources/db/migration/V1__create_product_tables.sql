-- SmartBill product-service schema (MySQL 8). Money DECIMAL(12,2); rates DECIMAL(5,2); UTC.

CREATE TABLE units (
    id            CHAR(36)     NOT NULL,
    tenant_id     VARCHAR(64)  NOT NULL,
    code          VARCHAR(10)  NOT NULL,
    name          VARCHAR(50)  NOT NULL,
    allow_decimal BOOLEAN      NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL,
    CONSTRAINT pk_units PRIMARY KEY (id),
    CONSTRAINT uk_units_tenant_code UNIQUE (tenant_id, code)
);

CREATE TABLE categories (
    id           CHAR(36)     NOT NULL,
    tenant_id    VARCHAR(64)  NOT NULL,
    name         VARCHAR(100) NOT NULL,
    parent_id    CHAR(36)     NULL,
    description  VARCHAR(500) NULL,
    status       VARCHAR(16)  NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL,
    CONSTRAINT pk_categories PRIMARY KEY (id),
    CONSTRAINT fk_categories_parent FOREIGN KEY (parent_id) REFERENCES categories (id)
);
CREATE INDEX ix_categories_tenant_parent ON categories (tenant_id, parent_id, status);

CREATE TABLE brands (
    id           CHAR(36)     NOT NULL,
    tenant_id    VARCHAR(64)  NOT NULL,
    name         VARCHAR(100) NOT NULL,
    description  VARCHAR(500) NULL,
    status       VARCHAR(16)  NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL,
    CONSTRAINT pk_brands PRIMARY KEY (id)
);
CREATE INDEX ix_brands_tenant_name ON brands (tenant_id, name);

CREATE TABLE products (
    id                 CHAR(36)      NOT NULL,
    tenant_id          VARCHAR(64)   NOT NULL,
    name               VARCHAR(200)  NOT NULL,
    sku                VARCHAR(64)   NOT NULL,
    barcode            VARCHAR(64)   NULL,
    description        VARCHAR(1000) NULL,
    category_id        CHAR(36)      NULL,
    brand_id           CHAR(36)      NULL,
    unit_id            CHAR(36)      NOT NULL,
    hsn_code           VARCHAR(8)    NULL,
    gst_rate           DECIMAL(5,2)  NOT NULL,
    cess_rate          DECIMAL(5,2)  NOT NULL,
    mrp                DECIMAL(12,2) NULL,
    purchase_price     DECIMAL(12,2) NOT NULL,
    selling_price      DECIMAL(12,2) NOT NULL,
    price_includes_tax BOOLEAN       NOT NULL,
    track_inventory    BOOLEAN       NOT NULL,
    reorder_level      DECIMAL(12,3) NULL,
    status             VARCHAR(16)   NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL,
    CONSTRAINT pk_products PRIMARY KEY (id),
    CONSTRAINT uk_products_tenant_sku UNIQUE (tenant_id, sku),
    CONSTRAINT uk_products_tenant_barcode UNIQUE (tenant_id, barcode),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT fk_products_brand FOREIGN KEY (brand_id) REFERENCES brands (id),
    CONSTRAINT fk_products_unit FOREIGN KEY (unit_id) REFERENCES units (id)
);
CREATE INDEX ix_products_tenant_status_name ON products (tenant_id, status, name);
CREATE INDEX ix_products_tenant_category ON products (tenant_id, category_id);

CREATE TABLE product_images (
    id           CHAR(36)     NOT NULL,
    tenant_id    VARCHAR(64)  NOT NULL,
    product_id   CHAR(36)     NOT NULL,
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(32)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    storage_key  VARCHAR(255) NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL,
    CONSTRAINT pk_product_images PRIMARY KEY (id),
    CONSTRAINT fk_product_images_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
);
CREATE INDEX ix_product_images_product ON product_images (tenant_id, product_id);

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
