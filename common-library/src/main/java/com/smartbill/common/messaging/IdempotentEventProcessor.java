package com.smartbill.common.messaging;

import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.common.util.DateTimeUtils;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Consumer;

/**
 * Runs an event handler at most once per consumer (Kafka delivers at least once).
 * <ol>
 *   <li>Sets the tenant context from the envelope ({@link TenantPrincipal#system}) and the
 *       correlation ID in the MDC, before the transaction opens.</li>
 *   <li>In one transaction: skips if a {@link ProcessedEvent} marker exists, otherwise runs the
 *       handler and writes the marker. If two instances race, the second commit hits the primary key,
 *       the record is retried, and the retry sees the marker and skips.</li>
 * </ol>
 * Handler exceptions roll everything back and propagate to the Kafka error handler (retry, then DLT).
 */
public class IdempotentEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(IdempotentEventProcessor.class);

    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;

    public IdempotentEventProcessor(EntityManager entityManager, TransactionTemplate transactionTemplate) {
        this.entityManager = entityManager;
        this.transactionTemplate = transactionTemplate;
    }

    /** @return true if the handler ran, false if the event had already been processed */
    public boolean process(String consumer, IncomingEvent event, Consumer<IncomingEvent> handler) {
        String previousCorrelation = MDC.get(CorrelationIdUtils.MDC_KEY);
        if (event.correlationId() != null) {
            MDC.put(CorrelationIdUtils.MDC_KEY, event.correlationId());
        }
        try {
            TenantPrincipal principal = event.tenantId() == null ? null : TenantPrincipal.system(event.tenantId());
            Boolean ran = TenantContext.callAs(principal, () -> transactionTemplate.execute(status -> {
                if (entityManager.find(ProcessedEvent.class, ProcessedEvent.key(consumer, event.eventId())) != null) {
                    log.debug("Skipping duplicate event {} ({}) for {}", event.eventId(), event.eventType(), consumer);
                    return false;
                }
                handler.accept(event);
                entityManager.persist(new ProcessedEvent(consumer, event.eventId(), event.eventType(),
                        DateTimeUtils.nowUtc()));
                return true;
            }));
            return Boolean.TRUE.equals(ran);
        } finally {
            if (previousCorrelation == null) {
                MDC.remove(CorrelationIdUtils.MDC_KEY);
            } else {
                MDC.put(CorrelationIdUtils.MDC_KEY, previousCorrelation);
            }
        }
    }
}
