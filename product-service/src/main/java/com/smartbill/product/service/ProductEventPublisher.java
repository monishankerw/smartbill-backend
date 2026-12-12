package com.smartbill.product.service;

import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.product.config.ProductProperties;
import com.smartbill.product.domain.Product;
import com.smartbill.product.domain.Unit;
import com.smartbill.product.mapper.ProductMapper;
import org.springframework.stereotype.Component;

/** Writes product events to the outbox inside the caller's transaction. */
@Component
public class ProductEventPublisher {

    private final OutboxEventPublisher outbox;
    private final ProductProperties properties;
    private final ProductMapper mapper;

    public ProductEventPublisher(OutboxEventPublisher outbox, ProductProperties properties, ProductMapper mapper) {
        this.outbox = outbox;
        this.properties = properties;
        this.mapper = mapper;
    }

    public void publish(String eventType, Product product, Unit unit) {
        String id = product.ensureId().toString();
        outbox.publish(properties.getTopics().getProducts(), "product", id, eventType, 1, product.getTenantId(),
                mapper.toSnapshot(product, unit));
    }
}
