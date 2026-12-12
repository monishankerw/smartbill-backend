package com.smartbill.common.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** {@code smartbill.messaging.*}: idempotent consumers and retry/dead-letter handling (opt-in). */
@ConfigurationProperties(prefix = "smartbill.messaging")
public class MessagingProperties {

    private boolean enabled = false;
    /** Retries after the first failed attempt, before the record goes to the DLT. */
    private int maxRetries = 4;
    private Duration initialInterval = Duration.ofMillis(500);
    private Duration maxInterval = Duration.ofSeconds(10);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public Duration getInitialInterval() {
        return initialInterval;
    }

    public void setInitialInterval(Duration initialInterval) {
        this.initialInterval = initialInterval;
    }

    public Duration getMaxInterval() {
        return maxInterval;
    }

    public void setMaxInterval(Duration maxInterval) {
        this.maxInterval = maxInterval;
    }
}
