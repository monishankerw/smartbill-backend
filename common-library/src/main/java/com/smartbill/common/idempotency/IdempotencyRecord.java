package com.smartbill.common.idempotency;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Remembers the outcome of a request sent with an {@code Idempotency-Key}, per tenant and scope.
 * DDL: {@code classpath:db/smartbill-common/idempotency_keys.sql}.
 */
@Entity
@Table(name = "idempotency_keys")
public class IdempotencyRecord extends TenantEntity {

    public enum Status { IN_PROGRESS, COMPLETED }

    @Column(name = "scope", length = 64, nullable = false, updatable = false)
    private String scope;

    @Column(name = "idem_key", length = 100, nullable = false, updatable = false)
    private String key;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", length = 64, nullable = false, updatable = false)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private Status status;

    @Column(name = "response_json", columnDefinition = "mediumtext")
    private String responseJson;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected IdempotencyRecord() {
    }

    IdempotencyRecord(String scope, String key, String requestHash, Instant expiresAt) {
        this.scope = scope;
        this.key = key;
        this.requestHash = requestHash;
        this.status = Status.IN_PROGRESS;
        this.expiresAt = expiresAt;
    }

    void complete(String responseJson) {
        this.status = Status.COMPLETED;
        this.responseJson = responseJson;
    }

    void fail(String errorCode, String errorMessage) {
        this.status = Status.COMPLETED;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage == null ? null : errorMessage.substring(0, Math.min(500, errorMessage.length()));
    }

    public String getScope() {
        return scope;
    }

    public String getKey() {
        return key;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public Status getStatus() {
        return status;
    }

    public String getResponseJson() {
        return responseJson;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
