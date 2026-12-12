package com.smartbill.common.outbox;

import com.smartbill.common.util.DateTimeUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Polls pending outbox rows and sends them in creation order. Rows are claimed with
 * {@code SELECT ... FOR UPDATE SKIP LOCKED}, so several service instances can run the relay
 * without sending a row twice. On the first failure the batch stops (preserving order), the row
 * is retried with exponential backoff, and after {@code max-attempts} it is marked FAILED.
 * Delivery is at-least-once: consumers must deduplicate on {@code eventId}.
 */
public class OutboxRelay implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    /** Hibernate's lock-timeout value for SKIP LOCKED. */
    private static final int SKIP_LOCKED = -2;
    private static final Duration PURGE_INTERVAL = Duration.ofHours(1);

    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;
    private final OutboxMessageSender sender;
    private final OutboxProperties.Relay settings;
    private ScheduledExecutorService executor;
    private volatile boolean running;
    private volatile Instant lastPurge = Instant.EPOCH;

    public OutboxRelay(EntityManager entityManager, TransactionTemplate transactionTemplate,
                       OutboxMessageSender sender, OutboxProperties.Relay settings) {
        this.entityManager = entityManager;
        this.transactionTemplate = transactionTemplate;
        this.sender = sender;
        this.settings = settings;
    }

    /**
     * Sends at most one batch.
     *
     * @return number of rows published
     */
    public int relayOnce() {
        Integer published = transactionTemplate.execute(status -> {
            Instant now = DateTimeUtils.nowUtc();
            List<OutboxEvent> batch = entityManager.createQuery("""
                            select e from OutboxEvent e
                            where e.status = :status and e.availableAt <= :now
                            order by e.createdAt, e.id""", OutboxEvent.class)
                    .setParameter("status", OutboxStatus.PENDING)
                    .setParameter("now", now)
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                    .setHint("jakarta.persistence.lock.timeout", SKIP_LOCKED)
                    .setMaxResults(settings.getBatchSize())
                    .getResultList();
            int sent = 0;
            for (OutboxEvent event : batch) {
                try {
                    sender.send(event);
                    event.markPublished(DateTimeUtils.nowUtc());
                    sent++;
                } catch (Exception e) {
                    if (e instanceof InterruptedException) {
                        Thread.currentThread().interrupt();
                    }
                    Instant next = DateTimeUtils.nowUtc().plus(backoff(event.getAttempts() + 1));
                    event.markFailedAttempt(e.toString(), next, settings.getMaxAttempts());
                    if (event.getStatus() == OutboxStatus.FAILED) {
                        log.error("Outbox event {} ({}) failed permanently after {} attempts: {}", event.getId(),
                                event.getEventType(), event.getAttempts(), e.toString());
                    } else {
                        log.warn("Outbox event {} ({}) not sent, attempt {}: {}", event.getId(), event.getEventType(),
                                event.getAttempts(), e.toString());
                    }
                    break;
                }
            }
            return sent;
        });
        return published == null ? 0 : published;
    }

    /** Deletes published rows older than the retention period. */
    public int purgePublished() {
        Instant cutoff = DateTimeUtils.nowUtc().minus(settings.getRetention());
        Integer deleted = transactionTemplate.execute(status -> entityManager.createQuery(
                        "delete from OutboxEvent e where e.status = :status and e.publishedAt < :cutoff")
                .setParameter("status", OutboxStatus.PUBLISHED)
                .setParameter("cutoff", cutoff)
                .executeUpdate());
        return deleted == null ? 0 : deleted;
    }

    Duration backoff(int attempt) {
        long factor = 1L << Math.min(attempt - 1, 20);
        Duration candidate = settings.getInitialBackoff().multipliedBy(factor);
        return candidate.compareTo(settings.getMaxBackoff()) > 0 ? settings.getMaxBackoff() : candidate;
    }

    private void tick() {
        try {
            int sent;
            do {
                sent = relayOnce();
            } while (running && sent == settings.getBatchSize());
            Instant now = DateTimeUtils.nowUtc();
            if (now.isAfter(lastPurge.plus(PURGE_INTERVAL))) {
                lastPurge = now;
                int purged = purgePublished();
                if (purged > 0) {
                    log.info("Purged {} published outbox events", purged);
                }
            }
        } catch (RuntimeException e) {
            log.warn("Outbox relay run failed: {}", e.toString());
        }
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "outbox-relay");
            thread.setDaemon(true);
            return thread;
        });
        long interval = settings.getPollInterval().toMillis();
        executor.scheduleWithFixedDelay(this::tick, interval, interval, TimeUnit.MILLISECONDS);
        running = true;
    }

    @Override
    public synchronized void stop() {
        running = false;
        if (executor != null) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public boolean isAutoStartup() {
        return settings.isEnabled();
    }
}
