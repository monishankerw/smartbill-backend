package com.smartbill.product.messaging;

import com.smartbill.common.messaging.IdempotentEventProcessor;
import com.smartbill.common.messaging.IncomingEvent;
import com.smartbill.common.messaging.IncomingEventReader;
import com.smartbill.product.events.ProductEvents;
import com.smartbill.product.service.CatalogServices;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** A new tenant gets the standard units (PCS, KG, L, …) so products can be created right away. */
@Component
public class TenantEventsListener {

    public static final String CONSUMER = "product-service";
    private static final Logger log = LoggerFactory.getLogger(TenantEventsListener.class);

    private final IncomingEventReader reader;
    private final IdempotentEventProcessor processor;
    private final CatalogServices.UnitService units;

    public TenantEventsListener(IncomingEventReader reader, IdempotentEventProcessor processor,
                                CatalogServices.UnitService units) {
        this.reader = reader;
        this.processor = processor;
        this.units = units;
    }

    @KafkaListener(id = "product-tenant-events", topics = "${smartbill.product.topics.tenants:smartbill.tenant.tenants}",
            groupId = "${spring.application.name}")
    public void onMessage(ConsumerRecord<String, String> record) {
        IncomingEvent event = reader.read(record.value());
        processor.process(CONSUMER, event, this::dispatch);
    }

    void dispatch(IncomingEvent event) {
        if (ProductEvents.TENANT_CREATED.equals(event.eventType()) && event.tenantId() != null) {
            int created = units.seedDefaults();
            log.info("Seeded {} default units for tenant {}", created, event.tenantId());
        }
    }
}
