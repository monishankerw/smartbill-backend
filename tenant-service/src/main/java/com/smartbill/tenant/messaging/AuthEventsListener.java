package com.smartbill.tenant.messaging;

import com.smartbill.common.messaging.IdempotentEventProcessor;
import com.smartbill.common.messaging.IncomingEvent;
import com.smartbill.common.messaging.IncomingEventReader;
import com.smartbill.tenant.events.TenantEvents;
import com.smartbill.tenant.service.OnboardingService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consumes auth events: a new owner registration becomes a tenant with a primary shop. */
@Component
public class AuthEventsListener {

    public static final String CONSUMER = "tenant-service";
    private static final Logger log = LoggerFactory.getLogger(AuthEventsListener.class);

    private final IncomingEventReader reader;
    private final IdempotentEventProcessor processor;
    private final OnboardingService onboarding;

    public AuthEventsListener(IncomingEventReader reader, IdempotentEventProcessor processor,
                              OnboardingService onboarding) {
        this.reader = reader;
        this.processor = processor;
        this.onboarding = onboarding;
    }

    @KafkaListener(id = "tenant-auth-events", topics = "${smartbill.tenant.topics.user-registered:smartbill.auth.user-registered}",
            groupId = "${spring.application.name}")
    public void onMessage(ConsumerRecord<String, String> record) {
        IncomingEvent event = reader.read(record.value());
        processor.process(CONSUMER, event, this::dispatch);
    }

    void dispatch(IncomingEvent event) {
        if (TenantEvents.AUTH_USER_REGISTERED.equals(event.eventType())) {
            onboarding.onUserRegistered(event.payload(TenantEvents.UserRegistered.class));
        } else {
            log.debug("Ignoring event type {}", event.eventType());
        }
    }
}
