package com.smartbill.auth.service;

import com.smartbill.auth.events.AuthEvents;
import com.smartbill.common.messaging.IdempotentEventProcessor;
import com.smartbill.common.messaging.IncomingEvent;
import com.smartbill.common.messaging.IncomingEventReader;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consumes {@code smartbill.user.staff}: invitations and access changes from the user service. */
@Component
public class StaffEventsListener {

    public static final String CONSUMER = "auth-service";
    private static final Logger log = LoggerFactory.getLogger(StaffEventsListener.class);

    private final IncomingEventReader reader;
    private final IdempotentEventProcessor processor;
    private final StaffAccountService staffAccounts;

    public StaffEventsListener(IncomingEventReader reader, IdempotentEventProcessor processor,
                               StaffAccountService staffAccounts) {
        this.reader = reader;
        this.processor = processor;
        this.staffAccounts = staffAccounts;
    }

    @KafkaListener(id = "auth-staff-events", topics = "${smartbill.auth.topics.staff:smartbill.user.staff}",
            groupId = "${spring.application.name}")
    public void onMessage(ConsumerRecord<String, String> record) {
        IncomingEvent event = reader.read(record.value());
        processor.process(CONSUMER, event, this::dispatch);
    }

    void dispatch(IncomingEvent event) {
        switch (event.eventType()) {
            case AuthEvents.STAFF_INVITED -> staffAccounts.onStaffInvited(event.payload(AuthEvents.StaffInvited.class));
            case AuthEvents.ACCESS_CHANGED -> staffAccounts.onAccessChanged(event.payload(AuthEvents.AccessChanged.class));
            default -> log.debug("Ignoring event type {}", event.eventType());
        }
    }
}
