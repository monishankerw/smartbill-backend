package com.smartbill.auth.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Single-instance store for tests and local runs. Expired windows are swept lazily. */
public class InMemoryRateLimitStore implements RateLimitStore {

    private record Window(long startMillis, long lengthMillis, AtomicLong count) {
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;
    private final AtomicLong operations = new AtomicLong();

    public InMemoryRateLimitStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public long increment(String key, Duration window) {
        long now = clock.millis();
        long length = window.toMillis();
        Window current = windows.compute(key, (k, existing) ->
                existing == null || now - existing.startMillis() >= existing.lengthMillis()
                        ? new Window(now, length, new AtomicLong()) : existing);
        long count = current.count().incrementAndGet();
        if (operations.incrementAndGet() % 10_000 == 0) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= e.getValue().lengthMillis());
        }
        return count;
    }
}
