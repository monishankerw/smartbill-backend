package com.smartbill.auth.ratelimit;

import java.time.Duration;

/** Fixed-window counter: increments and returns the count of {@code key} in the current window. */
public interface RateLimitStore {

    long increment(String key, Duration window);
}
