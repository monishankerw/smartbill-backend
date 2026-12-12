-- API catalog alignment: tenant custom roles (POST/PUT/DELETE /api/v1/roles) and their assignment.

CREATE TABLE custom_roles (
    id          CHAR(36)     NOT NULL,
    tenant_id   VARCHAR(64)  NOT NULL,
    name        VARCHAR(50)  NOT NULL,
    description VARCHAR(255) NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    created_by  VARCHAR(64)  NULL,
    updated_by  VARCHAR(64)  NULL,
    version     BIGINT       NOT NULL,
    CONSTRAINT pk_custom_roles PRIMARY KEY (id),
    CONSTRAINT uk_custom_roles_tenant_name UNIQUE (tenant_id, name)
);

CREATE TABLE custom_role_permissions (
    role_id    CHAR(36)    NOT NULL,
    permission VARCHAR(64) NOT NULL,
    CONSTRAINT pk_custom_role_permissions PRIMARY KEY (role_id, permission),
    CONSTRAINT fk_custom_role_permissions_role FOREIGN KEY (role_id) REFERENCES custom_roles (id) ON DELETE CASCADE
);

CREATE TABLE staff_custom_roles (
    staff_id CHAR(36) NOT NULL,
    role_id  CHAR(36) NOT NULL,
    CONSTRAINT pk_staff_custom_roles PRIMARY KEY (staff_id, role_id),
    CONSTRAINT fk_staff_custom_roles_staff FOREIGN KEY (staff_id) REFERENCES staff_members (id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_custom_roles_role FOREIGN KEY (role_id) REFERENCES custom_roles (id)
);
CREATE INDEX ix_staff_custom_roles_role ON staff_custom_roles (role_id);
