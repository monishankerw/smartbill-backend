package com.smartbill.common.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IdGeneratorTest {

    @Test
    void generatesUniqueVersion7Uuids() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            ids.add(IdGenerator.newId());
        }
        assertThat(new HashSet<>(ids)).hasSize(10_000);
        assertThat(ids).allSatisfy(id -> {
            assertThat(id.version()).isEqualTo(7);
            assertThat(id.variant()).isEqualTo(2);
        });
    }

    @Test
    void idsAreTimeOrderedAcrossMilliseconds() throws InterruptedException {
        UUID first = IdGenerator.newId();
        Thread.sleep(3);
        UUID second = IdGenerator.newId();
        assertThat(second.toString()).isGreaterThan(first.toString());
        assertThat(first.getMostSignificantBits() >>> 16).isCloseTo(System.currentTimeMillis(),
                org.assertj.core.api.Assertions.within(5_000L));
    }
}
