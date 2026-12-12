package com.smartbill.common.idempotency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.SmartBillException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.util.DateTimeUtils;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Exactly-once handling of client retries carrying an {@code Idempotency-Key} header.
 * <ol>
 *   <li>The key is claimed (IN_PROGRESS) in its own transaction; a concurrent duplicate gets 409.</li>
 *   <li>The action runs and the record becomes COMPLETED with the JSON result <em>in the same
 *       transaction</em>, so a crash can never leave a done operation looking undone.</li>
 *   <li>A retry with the same key and the same request body replays the stored result (or the stored
 *       4xx error); the same key with a different body is 422.</li>
 *   <li>Unexpected (5xx) failures release the key so the client may retry. A claim abandoned by a
 *       crashed instance can be re-claimed after {@link #STALE_AFTER}.</li>
 * </ol>
 */
public class IdempotencyService {

    public static final String HEADER = "Idempotency-Key";
    static final Duration STALE_AFTER = Duration.ofMinutes(2);
    static final Duration RETENTION = Duration.ofHours(24);
    private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9._:-]{8,100}$");

    /** The result of an idempotent call, and whether it was replayed from an earlier request. */
    public record Result<T>(T value, boolean replayed) {
    }

    private final EntityManager entityManager;
    private final TransactionTemplate required;
    private final TransactionTemplate requiresNew;
    private final ObjectMapper objectMapper;

    public IdempotencyService(EntityManager entityManager, PlatformTransactionManager transactionManager,
                              ObjectMapper objectMapper) {
        this.entityManager = entityManager;
        this.objectMapper = objectMapper;
        this.required = new TransactionTemplate(transactionManager);
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public <T> Result<T> execute(String key, String scope, Object request, Class<T> resultType, Supplier<T> action) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new ValidationException(HEADER, "Send an Idempotency-Key header (8-100 of A-Z, 0-9, . _ : -)");
        }
        String hash = hash(request);
        IdempotencyRecord previous = claim(scope, key, hash);
        if (previous != null) {
            return replay(previous, resultType);
        }
        try {
            T value = required.execute(status -> {
                T result = action.get();
                IdempotencyRecord record = find(scope, key);
                record.complete(write(result));
                return result;
            });
            return new Result<>(value, false);
        } catch (SmartBillException e) {
            if (e.getErrorCode().status().is4xxClientError()) {
                requiresNew.executeWithoutResult(status -> find(scope, key).fail(e.getErrorCode().name(), e.getMessage()));
            } else {
                release(scope, key);
            }
            throw e;
        } catch (RuntimeException e) {
            release(scope, key);
            throw e;
        }
    }

    /** Returns the finished record to replay, or null after claiming the key for this request. */
    private IdempotencyRecord claim(String scope, String key, String hash) {
        try {
            return requiresNew.execute(status -> {
                IdempotencyRecord existing = find(scope, key);
                Instant now = DateTimeUtils.nowUtc();
                if (existing != null && existing.getExpiresAt().isBefore(now)) {
                    entityManager.remove(existing);
                    entityManager.flush();
                    existing = null;
                }
                if (existing != null) {
                    if (!existing.getRequestHash().equals(hash)) {
                        throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED, null);
                    }
                    if (existing.getStatus() == IdempotencyRecord.Status.COMPLETED) {
                        return existing;
                    }
                    if (existing.getUpdatedAt().isAfter(now.minus(STALE_AFTER))) {
                        throw new BusinessException(ErrorCode.IDEMPOTENCY_IN_PROGRESS, null);
                    }
                    entityManager.remove(existing);
                    entityManager.flush();
                }
                entityManager.persist(new IdempotencyRecord(scope, key, hash, now.plus(RETENTION)));
                entityManager.flush();
                return null;
            });
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_IN_PROGRESS, null);
        }
    }

    private <T> Result<T> replay(IdempotencyRecord record, Class<T> type) {
        if (record.getErrorCode() != null) {
            throw new ReplayedException(ErrorCode.valueOf(record.getErrorCode()), record.getErrorMessage());
        }
        try {
            return new Result<>(objectMapper.readValue(record.getResponseJson(), type), true);
        } catch (Exception e) {
            throw new IllegalStateException("Stored idempotent response is unreadable", e);
        }
    }

    private void release(String scope, String key) {
        requiresNew.executeWithoutResult(status -> {
            IdempotencyRecord record = find(scope, key);
            if (record != null && record.getStatus() == IdempotencyRecord.Status.IN_PROGRESS) {
                entityManager.remove(record);
            }
        });
    }

    private IdempotencyRecord find(String scope, String key) {
        List<IdempotencyRecord> found = entityManager.createQuery(
                        "select r from IdempotencyRecord r where r.scope = :scope and r.key = :key", IdempotencyRecord.class)
                .setParameter("scope", scope).setParameter("key", key).getResultList();
        return found.isEmpty() ? null : found.getFirst();
    }

    /** Deletes expired records (call periodically). */
    public int purgeExpired() {
        Integer deleted = requiresNew.execute(status -> entityManager
                .createQuery("delete from IdempotencyRecord r where r.expiresAt < :now")
                .setParameter("now", DateTimeUtils.nowUtc()).executeUpdate());
        return deleted == null ? 0 : deleted;
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Idempotent response is not serialisable", e);
        }
    }

    private String hash(Object request) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(request);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
        } catch (NoSuchAlgorithmException | com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Cannot fingerprint the request", e);
        }
    }

    /** A stored 4xx outcome returned again to a retry. */
    public static class ReplayedException extends SmartBillException {
        public ReplayedException(ErrorCode errorCode, String message) {
            super(errorCode, message);
        }
    }

}
