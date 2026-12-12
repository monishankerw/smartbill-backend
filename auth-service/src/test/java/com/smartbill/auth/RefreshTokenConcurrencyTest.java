package com.smartbill.auth;

import com.smartbill.auth.service.ClientInfo;
import com.smartbill.auth.service.TokenService;
import com.smartbill.common.exception.UnauthorizedException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** The same refresh token presented concurrently must be honoured at most once (row lock). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RefreshTokenConcurrencyTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private TokenService tokenService;

    @Test
    void concurrentRefreshesOfOneTokenSucceedAtMostOnce() throws Exception {
        String refresh = AuthTestSupport.read(AuthTestSupport.register(mvc, AuthTestSupport.uniqueEmail()),
                "$.data.refreshToken");
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Boolean> attempt = () -> {
                start.await();
                try {
                    tokenService.refresh(refresh, new ClientInfo("10.9.9.9", "test"));
                    return true;
                } catch (UnauthorizedException e) {
                    return false;
                }
            };
            results.add(pool.submit(attempt));
        }
        start.countDown();
        int successes = 0;
        for (Future<Boolean> result : results) {
            if (result.get(30, TimeUnit.SECONDS)) {
                successes++;
            }
        }
        pool.shutdown();
        assertThat(successes).isEqualTo(1);
    }
}
