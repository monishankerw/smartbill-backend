package com.smartbill.common.outbox;

/** Delivers one outbox row to the message broker; must block until the broker acknowledges it. */
@FunctionalInterface
public interface OutboxMessageSender {

    void send(OutboxEvent event) throws Exception;
}
