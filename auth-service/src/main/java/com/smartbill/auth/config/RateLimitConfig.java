package com.smartbill.auth.config;

import com.smartbill.auth.ratelimit.AuthRateLimiter;
import com.smartbill.auth.ratelimit.InMemoryRateLimitStore;
import com.smartbill.auth.ratelimit.RateLimitStore;
import com.smartbill.auth.ratelimit.RedisRateLimitStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class RateLimitConfig {

    @Bean
    @ConditionalOnProperty(prefix = "smartbill.auth.rate-limit", name = "store", havingValue = "redis", matchIfMissing = true)
    RateLimitStore redisRateLimitStore(StringRedisTemplate redis) {
        return new RedisRateLimitStore(redis);
    }

    @Bean
    @ConditionalOnProperty(prefix = "smartbill.auth.rate-limit", name = "store", havingValue = "memory")
    RateLimitStore inMemoryRateLimitStore() {
        return new InMemoryRateLimitStore(Clock.systemUTC());
    }

    @Bean
    AuthRateLimiter authRateLimiter(RateLimitStore store, AuthProperties properties) {
        return new AuthRateLimiter(store, properties.getRateLimit());
    }
}
