package com.smartbill.user.messaging;

import com.smartbill.common.messaging.IdempotentEventProcessor;
import com.smartbill.common.messaging.IncomingEvent;
import com.smartbill.common.messaging.IncomingEventReader;
import com.smartbill.user.events.UserEvents;
import com.smartbill.user.service.AccessSyncService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consumes owner registrations, shop changes and invitation outcomes. */
@Component
public class UserEventsListener {

    public static final String CONSUMER = "user-service";
    private static final Logger log = LoggerFactory.getLogger(UserEventsListener.class);

    private final IncomingEventReader reader;
    private final IdempotentEventProcessor processor;
    private final AccessSyncService sync;

    public UserEventsListener(IncomingEventReader reader, IdempotentEventProcessor processor, AccessSyncService sync) {
        this.reader = reader;
        this.processor = processor;
        this.sync = sync;
    }

    @KafkaListener(id = "user-service-events", groupId = "${spring.application.name}", topics = {
            "${smartbill.user.topics.user-registered:smartbill.auth.user-registered}",
            "${smartbill.user.topics.auth-credentials:smartbill.auth.credentials}",
            "${smartbill.user.topics.shops:smartbill.tenant.shops}"})
    public void onMessage(ConsumerRecord<String, String> record) {
        IncomingEvent event = reader.read(record.value());
        processor.process(CONSUMER, event, this::dispatch);
    }

    void dispatch(IncomingEvent event) {
        switch (event.eventType()) {
            case UserEvents.AUTH_USER_REGISTERED -> sync.onOwnerRegistered(event.payload(UserEvents.UserRegistered.class));
            case UserEvents.TENANT_SHOP_CREATED, UserEvents.TENANT_SHOP_UPDATED ->
                    sync.onShopChanged(event.payload(UserEvents.ShopChanged.class));
            case UserEvents.AUTH_INVITATION_ACCEPTED ->
                    sync.onInvitationAccepted(event.payload(UserEvents.InvitationAccepted.class));
            case UserEvents.AUTH_CREDENTIAL_REJECTED ->
                    sync.onCredentialRejected(event.payload(UserEvents.CredentialRejected.class));
            default -> log.debug("Ignoring event type {}", event.eventType());
        }
    }
}
