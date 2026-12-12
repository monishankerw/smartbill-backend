-- API catalog alignment: e-mail/mobile verification OTPs and permissions from tenant custom roles.

ALTER TABLE auth_users ADD COLUMN mobile_verified BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE auth_otp_challenges (
    id             CHAR(36)     NOT NULL,
    user_id        CHAR(36)     NOT NULL,
    purpose        VARCHAR(32)  NOT NULL,
    destination    VARCHAR(254) NOT NULL,
    otp_hash       CHAR(64)     NOT NULL,
    otp_expires_at DATETIME(6)  NOT NULL,
    attempts       INT          NOT NULL,
    verified_at    DATETIME(6)  NULL,
    consumed_at    DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    CONSTRAINT pk_auth_otp_challenges PRIMARY KEY (id),
    CONSTRAINT fk_auth_otp_challenges_user FOREIGN KEY (user_id) REFERENCES auth_users (id) ON DELETE CASCADE
);
CREATE INDEX ix_auth_otp_challenges_user ON auth_otp_challenges (user_id, purpose, consumed_at);

CREATE TABLE auth_user_permissions (
    user_id    CHAR(36)    NOT NULL,
    permission VARCHAR(64) NOT NULL,
    CONSTRAINT pk_auth_user_permissions PRIMARY KEY (user_id, permission),
    CONSTRAINT fk_auth_user_permissions_user FOREIGN KEY (user_id) REFERENCES auth_users (id) ON DELETE CASCADE
);
