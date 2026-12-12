package com.smartbill.inventory.messaging;

import com.smartbill.common.messaging.IdempotentEventProcessor;
import com.smartbill.common.messaging.IncomingEvent;
import com.smartbill.common.messaging.IncomingEventReader;
import com.smartbill.inventory.events.InventoryEvents;
import com.smartbill.inventory.service.ReadModelSync;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consumes product and shop events into the inventory read models (deduplicated per event ID). */
@Component
public class InventoryEventsListener {

    public static final String CONSUMER = "inventory-service";
    private static final Logger log = LoggerFactory.getLogger(InventoryEventsListener.class);

    private final IncomingEventReader reader;
    private final IdempotentEventProcessor processor;
    private final ReadModelSync sync;

    public InventoryEventsListener(IncomingEventReader reader, IdempotentEventProcessor processor, ReadModelSync sync) {
        this.reader = reader;
        this.processor = processor;
        this.sync = sync;
    }

    @KafkaListener(id = "inventory-catalog-events", groupId = "${spring.application.name}", topics = {
            "${smartbill.inventory.topics.products:smartbill.product.products}",
            "${smartbill.inventory.topics.shops:smartbill.tenant.shops}"})
    public void onMessage(ConsumerRecord<String, String> record) {
        IncomingEvent event = reader.read(record.value());
        processor.process(CONSUMER, event, this::dispatch);
    }

    void dispatch(IncomingEvent event) {
        switch (event.eventType()) {
            case InventoryEvents.PRODUCT_CREATED, InventoryEvents.PRODUCT_UPDATED, InventoryEvents.PRODUCT_PRICE_CHANGED,
                 InventoryEvents.PRODUCT_STATUS_CHANGED -> sync.onProduct(event.payload(InventoryEvents.ProductSnapshot.class));
            case InventoryEvents.SHOP_CREATED, InventoryEvents.SHOP_UPDATED ->
                    sync.onShop(event.payload(InventoryEvents.ShopChanged.class));
            default -> log.debug("Ignoring event type {}", event.eventType());
        }
    }
}
