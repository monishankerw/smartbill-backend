package com.smartbill.common.messaging;

/**
 * Dead-letter topic naming: one DLT per source topic <em>and</em> consuming service, e.g.
 * {@code smartbill.auth.user-registered.tenant-service.DLT}, so a replay only reaches the service
 * that failed.
 */
public final class DeadLetterTopics {

    private DeadLetterTopics() {
    }

    public static String of(String topic, String applicationName) {
        return topic + "." + applicationName + ".DLT";
    }
}
