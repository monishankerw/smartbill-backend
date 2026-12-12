package com.smartbill.auth;

import com.smartbill.auth.config.AuthProperties;
import com.smartbill.auth.crypto.RsaKeyLoader;
import com.smartbill.auth.crypto.SecureTokens;
import com.smartbill.auth.ratelimit.AuthRateLimiter;
import com.smartbill.auth.ratelimit.InMemoryRateLimitStore;
import com.smartbill.auth.ratelimit.RateLimitRule;
import com.smartbill.auth.service.InputNormalizer;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.security.SmartBillRole;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UnitTests {

    @Nested
    class Keys {

        @Test
        void readsPemKeyPairWrittenByOpensslFormat(@TempDir Path dir) throws Exception {
            KeyPair pair = RsaKeyLoader.generate(2048);
            Path privatePem = dir.resolve("private.pem");
            Path publicPem = dir.resolve("public.pem");
            Files.writeString(privatePem, RsaKeyLoader.toPem(pair.getPrivate()));
            Files.writeString(publicPem, RsaKeyLoader.toPem(pair.getPublic()));

            var privateKey = RsaKeyLoader.readPrivateKey(new FileSystemResource(privatePem));
            var publicKey = RsaKeyLoader.readPublicKey(new FileSystemResource(publicPem));
            assertThat(privateKey.getEncoded()).isEqualTo(pair.getPrivate().getEncoded());
            assertThat(publicKey.getEncoded()).isEqualTo(pair.getPublic().getEncoded());
            assertThat(RsaKeyLoader.derivePublicKey(privateKey).getEncoded()).isEqualTo(publicKey.getEncoded());
        }

        @Test
        void rejectsWeakKeysPkcs1AndMissingFiles() {
            KeyPair weak = RsaKeyLoader.generate(1024);
            assertThatThrownBy(() -> RsaKeyLoader.readPrivateKey(pem(RsaKeyLoader.toPem(weak.getPrivate()))))
                    .hasMessageContaining("at least 2048");
            assertThatThrownBy(() -> RsaKeyLoader.readPrivateKey(pem("-----BEGIN RSA PRIVATE KEY-----\nAAAA\n-----END RSA PRIVATE KEY-----")))
                    .hasMessageContaining("openssl pkcs8");
            assertThatThrownBy(() -> RsaKeyLoader.readPublicKey(new FileSystemResource("/nonexistent/key.pem")))
                    .hasMessageContaining("not found");
        }

        private ByteArrayResource pem(String text) {
            return new ByteArrayResource(text.getBytes(StandardCharsets.US_ASCII), "test key");
        }
    }

    @Nested
    class Tokens {

        @Test
        void opaqueTokensAndCodesAreRandomAndHashed() {
            String a = SecureTokens.newOpaqueToken();
            assertThat(a).hasSize(43).matches("[A-Za-z0-9_-]+").isNotEqualTo(SecureTokens.newOpaqueToken());
            assertThat(SecureTokens.newNumericCode(6)).matches("\\d{6}");
            assertThat(SecureTokens.sha256("abc"))
                    .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
            assertThat(SecureTokens.hashesEqual(SecureTokens.sha256("x"), SecureTokens.sha256("x"))).isTrue();
            assertThat(SecureTokens.hashesEqual(SecureTokens.sha256("x"), null)).isFalse();
        }
    }

    @Nested
    class Inputs {

        @ParameterizedTest
        @ValueSource(strings = {"9876543210", "09876543210", "+91 98765 43210", "91-98765-43210", "(+91) 9876543210"})
        void normalisesIndianMobiles(String input) {
            assertThat(InputNormalizer.indianMobile(input)).isEqualTo("+919876543210");
        }

        @ParameterizedTest
        @ValueSource(strings = {"12345", "5876543210", "+1 4155550100", "98765432101"})
        void rejectsInvalidMobiles(String input) {
            assertThatThrownBy(() -> InputNormalizer.indianMobile(input)).isInstanceOf(ValidationException.class);
        }

        @Test
        void gstinAndEmail() {
            assertThat(InputNormalizer.gstin(" 27abcde1234f1z5 ")).isEqualTo("27ABCDE1234F1Z5");
            assertThat(InputNormalizer.gstin("")).isNull();
            assertThatThrownBy(() -> InputNormalizer.gstin("27ABCDE1234F1Y5")).isInstanceOf(ValidationException.class);
            assertThat(InputNormalizer.email("  Owner@Shop.IN ")).isEqualTo("owner@shop.in");
        }

        @Test
        void passwordPolicy() {
            InputNormalizer.checkPassword("Str0ng-passphrase", "owner@shop.in", "password");
            assertThatThrownBy(() -> InputNormalizer.checkPassword("short1", null, "password"))
                    .isInstanceOf(ValidationException.class);
            assertThatThrownBy(() -> InputNormalizer.checkPassword("noDigitsHere", null, "password"))
                    .isInstanceOf(ValidationException.class);
            assertThatThrownBy(() -> InputNormalizer.checkPassword("ramesh2024!", "ramesh@shop.in", "password"))
                    .hasMessageContaining("e-mail");
        }
    }

    @Nested
    class Permissions {

        @Test
        void rolesMapToExpectedPermissions() {
            assertThat(RolePermissions.forRoles(Set.of(SmartBillRole.SHOP_OWNER))).containsAll(RolePermissions.ALL);
            Set<String> cashier = RolePermissions.forRoles(Set.of(SmartBillRole.CASHIER));
            assertThat(cashier).contains("invoice:create", "payment:collect").doesNotContain("payment:refund", "user:manage");
            assertThat(RolePermissions.forRoles(Set.of(SmartBillRole.MANAGER))).doesNotContain("subscription:manage");
            assertThat(RolePermissions.forRoles(Set.of(SmartBillRole.SUPER_ADMIN))).contains("platform:admin");
            assertThat(RolePermissions.forRoles(List.of(SmartBillRole.ACCOUNTANT, SmartBillRole.INVENTORY_MANAGER)))
                    .contains("report:read", "inventory:write");
        }
    }

    @Nested
    class RateLimits {

        /** A clock the test can move forward. */
        static class MutableClock extends Clock {
            final AtomicLong millis = new AtomicLong(Instant.parse("2026-12-12T00:00:00Z").toEpochMilli());

            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return Instant.ofEpochMilli(millis.get());
            }
        }

        @Test
        void fixedWindowLimitsAndResets() {
            MutableClock clock = new MutableClock();
            AuthProperties.RateLimit config = new AuthProperties.RateLimit();
            config.getLimits().put("login-per-ip", new AuthProperties.Limit(3, Duration.ofMinutes(1)));
            AuthRateLimiter limiter = new AuthRateLimiter(new InMemoryRateLimitStore(clock), config);

            for (int i = 0; i < 3; i++) {
                limiter.check(RateLimitRule.LOGIN_PER_IP, "1.2.3.4");
            }
            assertThatThrownBy(() -> limiter.check(RateLimitRule.LOGIN_PER_IP, "1.2.3.4"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.RATE_LIMIT_EXCEEDED);
            limiter.check(RateLimitRule.LOGIN_PER_IP, "5.6.7.8");

            clock.millis.addAndGet(Duration.ofMinutes(1).toMillis());
            limiter.check(RateLimitRule.LOGIN_PER_IP, "1.2.3.4");
        }

        @Test
        void storeFailureFailsOpenOrClosedAsConfigured() {
            AuthProperties.RateLimit config = new AuthProperties.RateLimit();
            AuthRateLimiter open = new AuthRateLimiter((key, window) -> {
                throw new IllegalStateException("redis down");
            }, config);
            open.check(RateLimitRule.LOGIN_PER_IP, "1.2.3.4");

            config.setFailOpen(false);
            assertThatThrownBy(() -> open.check(RateLimitRule.LOGIN_PER_IP, "1.2.3.4"))
                    .extracting("errorCode").isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }
}
