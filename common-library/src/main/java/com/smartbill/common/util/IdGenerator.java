package com.smartbill.common.util;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Generates time-ordered UUIDs (RFC 9562 version 7). They sort by creation time, which keeps
 * B-tree primary-key inserts local in MySQL, and they are safe to create in any service before
 * a row is persisted, for example to reference an aggregate in an outbox event.
 */
public final class IdGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    private IdGenerator() {
    }

    public static UUID newId() {
        long timestamp = System.currentTimeMillis();
        long randA = RANDOM.nextInt(1 << 12);
        long randB = RANDOM.nextLong();
        long mostSignificant = (timestamp << 16) | (0x7L << 12) | randA;
        long leastSignificant = (0x2L << 62) | (randB & 0x3FFF_FFFF_FFFF_FFFFL);
        return new UUID(mostSignificant, leastSignificant);
    }
}
