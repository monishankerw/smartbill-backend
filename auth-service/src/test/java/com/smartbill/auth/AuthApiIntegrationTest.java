package com.smartbill.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import static com.smartbill.auth.AuthTestSupport.PASSWORD;
import static com.smartbill.auth.AuthTestSupport.freshIp;
import static com.smartbill.auth.AuthTestSupport.ip;
import static com.smartbill.auth.AuthTestSupport.json;
import static com.smartbill.auth.AuthTestSupport.loginBody;
import static com.smartbill.auth.AuthTestSupport.read;
import static com.smartbill.auth.AuthTestSupport.register;
import static com.smartbill.auth.AuthTestSupport.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;

    private String login(String email, String password) throws Exception {
        return mvc.perform(json("/api/v1/auth/login", loginBody(email, password, false))).andReturn()
                .getResponse().getContentAsString();
    }

    private JsonNode outboxPayload(String userId, String eventType) throws Exception {
        List<String> payloads = jdbc.queryForList(
                "select payload from outbox_events where aggregate_id = ? and event_type = ? order by created_at desc",
                String.class, userId, eventType);
        assertThat(payloads).as("outbox event %s for %s", eventType, userId).isNotEmpty();
        return objectMapper.readTree(payloads.getFirst());
    }

    @Nested
    class Registration {

        @Test
        void createsOwnerTenantSessionAndOutboxEvent() throws Exception {
            String email = uniqueEmail();
            MvcResult result = mvc.perform(json("/api/v1/auth/register", AuthTestSupport.registerBody(email.toUpperCase())))
                    .andExpect(status().isCreated())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                    .andExpect(jsonPath("$.data.user.email").value(email))
                    .andExpect(jsonPath("$.data.user.phone").value("+919876543210"))
                    .andExpect(jsonPath("$.data.user.role").value("SHOP_OWNER"))
                    .andExpect(jsonPath("$.data.user.active").value(true))
                    .andExpect(jsonPath("$.data.refreshTokenId").doesNotExist())
                    .andReturn();

            String userId = read(result, "$.data.user.id");
            String tenantId = read(result, "$.data.user.tenantId");
            assertThat(userId).hasSize(36);
            assertThat(tenantId).hasSize(36).isNotEqualTo(userId);

            JsonNode event = outboxPayload(userId, "auth.user-registered");
            assertThat(event.get("tenantId").asText()).isEqualTo(tenantId);
            assertThat(event.at("/payload/businessName").asText()).isEqualTo("Verma Kirana Store");
            assertThat(event.at("/payload/gstin").asText()).isEqualTo("27ABCDE1234F1Z5");
            assertThat(event.at("/payload/email").asText()).isEqualTo(email);
            assertThat(jdbc.queryForObject("select topic from outbox_events where aggregate_id = ?", String.class, userId))
                    .isEqualTo("smartbill.auth.user-registered");

            String storedHash = jdbc.queryForObject("select password_hash from auth_users where id = ?", String.class, userId);
            assertThat(storedHash).startsWith("{bcrypt}$2").doesNotContain(PASSWORD);
        }

        @Test
        void duplicateEmailIsRejectedWith409() throws Exception {
            String email = uniqueEmail();
            register(mvc, email);
            mvc.perform(json("/api/v1/auth/register", AuthTestSupport.registerBody(email)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));
        }

        @Test
        void invalidInputIsRejectedWithFieldErrors() throws Exception {
            mvc.perform(json("/api/v1/auth/register", """
                            {"name":"","email":"not-an-email","phone":"123","password":"x","businessName":""}"""))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));

            mvc.perform(json("/api/v1/auth/register", """
                            {"name":"A","email":"%s","phone":"12345","password":"%s","businessName":"B"}"""
                            .formatted(uniqueEmail(), PASSWORD)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("phone"));

            mvc.perform(json("/api/v1/auth/register", """
                            {"name":"A","email":"%s","phone":"9876543210","password":"onlyletters","businessName":"B"}"""
                            .formatted(uniqueEmail())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("password"));
        }
    }

    @Nested
    class Tokens {

        @Test
        void accessTokenIsRs256SignedWithPublishedKeyAndCarriesTenantClaims() throws Exception {
            MvcResult registered = register(mvc, uniqueEmail());
            String token = read(registered, "$.data.token");

            String jwksJson = mvc.perform(get("/oauth2/jwks")).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JWKSet jwks = JWKSet.parse(jwksJson);
            assertThat(jwksJson).doesNotContain("\"d\"").as("no private key material published");

            SignedJWT jwt = SignedJWT.parse(token);
            assertThat(jwt.getHeader().getAlgorithm().getName()).isEqualTo("RS256");
            RSAKey key = (RSAKey) jwks.getKeyByKeyId(jwt.getHeader().getKeyID());
            assertThat(key).isNotNull();
            assertThat(jwt.verify(new RSASSAVerifier(key))).isTrue();

            var claims = jwt.getJWTClaimsSet();
            assertThat(claims.getIssuer()).isEqualTo("https://auth.test.smartbill");
            assertThat(claims.getAudience()).containsExactly("smartbill-api");
            assertThat(claims.getSubject()).isEqualTo(read(registered, "$.data.user.id"));
            assertThat(claims.getStringClaim("tenant_id")).isEqualTo(read(registered, "$.data.user.tenantId"));
            assertThat(claims.getStringListClaim("roles")).containsExactly("SHOP_OWNER");
            assertThat(claims.getStringListClaim("permissions")).contains("invoice:create", "user:manage");
            assertThat(claims.getJWTID()).isNotBlank();
            long ttlSeconds = (claims.getExpirationTime().getTime() - claims.getIssueTime().getTime()) / 1000;
            assertThat(ttlSeconds).isEqualTo(15 * 60);
        }

        @Test
        void refreshRotatesAndReuseRevokesTheWholeFamily() throws Exception {
            MvcResult registered = register(mvc, uniqueEmail());
            String first = read(registered, "$.data.refreshToken");

            MvcResult refreshed = mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + first + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.token").isNotEmpty())
                    .andReturn();
            String second = read(refreshed, "$.data.refreshToken");
            assertThat(second).isNotEqualTo(first);

            // The old token is replayed (e.g. stolen): rejected, and the family is revoked.
            mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + first + "\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));
            // So the legitimate newer token no longer works either.
            mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + second + "\"}"))
                    .andExpect(status().isUnauthorized());

            String userId = read(registered, "$.data.user.id");
            assertThat(jdbc.queryForList("select revoke_reason from auth_refresh_tokens where user_id = ?",
                    String.class, userId)).containsOnly("ROTATED", "REUSE_DETECTED");
        }

        @Test
        void unknownRefreshTokenIs401() throws Exception {
            mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"does-not-exist\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void logoutRevokesTheSessionAndIsIdempotent() throws Exception {
            String refresh = read(register(mvc, uniqueEmail()), "$.data.refreshToken");
            mvc.perform(json("/api/v1/auth/logout", "{\"refreshToken\":\"" + refresh + "\"}"))
                    .andExpect(status().isOk());
            mvc.perform(json("/api/v1/auth/logout", "{\"refreshToken\":\"" + refresh + "\"}"))
                    .andExpect(status().isOk());
            mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void logoutAllRevokesEverySession() throws Exception {
            String email = uniqueEmail();
            MvcResult registered = register(mvc, email);
            String otherDevice = read(mvc.perform(json("/api/v1/auth/login", loginBody(email, PASSWORD, true)))
                    .andReturn(), "$.data.refreshToken");

            mvc.perform(post("/api/v1/auth/logout-all").with(freshIp())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + read(registered, "$.data.token")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value("Signed out of 2 session(s)"));
            mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + otherDevice + "\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void clientCredentialsTokenForInternalServices() throws Exception {
            String basic = Base64.getEncoder().encodeToString("smartbill-internal:test-internal-secret".getBytes());
            MvcResult result = mvc.perform(post("/oauth2/token")
                            .header(HttpHeaders.AUTHORIZATION, "Basic " + basic)
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .param("grant_type", "client_credentials")
                            .param("scope", "internal.read"))
                    .andExpect(status().isOk())
                    .andReturn();
            SignedJWT jwt = SignedJWT.parse(read(result, "$.access_token"));
            assertThat(jwt.getHeader().getKeyID()).isNotBlank();
            assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("smartbill-internal");
            assertThat(jwt.getJWTClaimsSet().getAudience()).contains("smartbill-api");

            mvc.perform(post("/oauth2/token")
                            .header(HttpHeaders.AUTHORIZATION, "Basic " + Base64.getEncoder()
                                    .encodeToString("smartbill-internal:wrong".getBytes()))
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .param("grant_type", "client_credentials"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void authorizationServerMetadataIsPublished() throws Exception {
            mvc.perform(get("/.well-known/oauth-authorization-server"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.issuer").value("https://auth.test.smartbill"))
                    .andExpect(jsonPath("$.jwks_uri").value("https://auth.test.smartbill/oauth2/jwks"));
        }
    }

    @Nested
    class Login {

        @Test
        void loginReturnsSessionAndProfileEndpointWorks() throws Exception {
            String email = uniqueEmail();
            register(mvc, email);
            MvcResult result = mvc.perform(json("/api/v1/auth/login", loginBody(email, PASSWORD, true)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.user.email").value(email))
                    .andReturn();
            long refreshExpires = Long.parseLong(read(result, "$.data.refreshExpiresAt"));
            assertThat(refreshExpires - System.currentTimeMillis()).as("remember me = 30 days")
                    .isGreaterThan(29L * 24 * 3600 * 1000);

            mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + read(result, "$.data.token")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.email").value(email))
                    .andExpect(jsonPath("$.data.roles[0]").value("SHOP_OWNER"));
        }

        @Test
        void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
            String email = uniqueEmail();
            register(mvc, email);
            String wrongPassword = login(email, "Wrong-passw0rd");
            String unknownUser = login(uniqueEmail(), "Wrong-passw0rd");
            assertThat(objectMapper.readTree(wrongPassword).get("errorCode").asText()).isEqualTo("INVALID_CREDENTIALS");
            assertThat(objectMapper.readTree(wrongPassword).get("message"))
                    .isEqualTo(objectMapper.readTree(unknownUser).get("message"));
        }

        @Test
        void accountLocksAfterRepeatedFailuresEvenForTheRightPassword() throws Exception {
            String email = uniqueEmail();
            register(mvc, email);
            for (int i = 0; i < 4; i++) {
                mvc.perform(json("/api/v1/auth/login", loginBody(email, "Wrong-passw0rd", false)))
                        .andExpect(status().isUnauthorized());
            }
            mvc.perform(json("/api/v1/auth/login", loginBody(email, "Wrong-passw0rd", false)))
                    .andExpect(status().isLocked())
                    .andExpect(jsonPath("$.errorCode").value("ACCOUNT_LOCKED"));
            mvc.perform(json("/api/v1/auth/login", loginBody(email, PASSWORD, false)))
                    .andExpect(status().isLocked());
        }

        @Test
        void loginIsRateLimitedPerIp() throws Exception {
            String email = uniqueEmail();
            register(mvc, email);
            int tooMany = 0;
            for (int i = 0; i < 25; i++) {
                int status = mvc.perform(post("/api/v1/auth/login").with(ip("192.0.2.77"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(loginBody(uniqueEmail(), "Wrong-passw0rd", false)))
                        .andReturn().getResponse().getStatus();
                if (status == 429) {
                    tooMany++;
                }
            }
            assertThat(tooMany).as("requests 21-25 from one IP are throttled").isEqualTo(5);
        }

        @Test
        void protectedEndpointsNeedAValidToken() throws Exception {
            mvc.perform(get("/api/v1/auth/me"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
            mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer garbage"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));
        }
    }

    @Nested
    class Passwords {

        private String requestOtp(String email, String userId) throws Exception {
            mvc.perform(json("/api/v1/auth/forgot-password", "{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isAccepted());
            return outboxPayload(userId, "auth.password-reset-requested").at("/payload/otp").asText();
        }

        @Test
        void forgotVerifyResetFlowChangesPasswordAndRevokesSessions() throws Exception {
            String email = uniqueEmail();
            MvcResult registered = register(mvc, email);
            String userId = read(registered, "$.data.user.id");
            String oldRefresh = read(registered, "$.data.refreshToken");

            String otp = requestOtp(email, userId);
            assertThat(otp).matches("\\d{6}");

            MvcResult verified = mvc.perform(json("/api/v1/auth/verify-otp",
                            "{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\"}"))
                    .andExpect(status().isOk())
                    .andReturn();
            String resetToken = read(verified, "$.data.resetToken");

            mvc.perform(json("/api/v1/auth/reset-password", """
                            {"email":"%s","resetToken":"%s","password":"N3w-passphrase"}""".formatted(email, resetToken)))
                    .andExpect(status().isOk());

            mvc.perform(json("/api/v1/auth/login", loginBody(email, PASSWORD, false))).andExpect(status().isUnauthorized());
            mvc.perform(json("/api/v1/auth/login", loginBody(email, "N3w-passphrase", false))).andExpect(status().isOk());
            mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + oldRefresh + "\"}"))
                    .andExpect(status().isUnauthorized());
            // The reset token is single use.
            mvc.perform(json("/api/v1/auth/reset-password", """
                            {"email":"%s","resetToken":"%s","password":"An0ther-passphrase"}""".formatted(email, resetToken)))
                    .andExpect(status().isBadRequest());
            assertThat(outboxPayload(userId, "auth.password-changed").at("/payload/via").asText())
                    .isEqualTo("reset-password");
        }

        @Test
        void forgotPasswordDoesNotRevealWhetherAnAccountExists() throws Exception {
            String unknown = mvc.perform(json("/api/v1/auth/forgot-password", "{\"email\":\"" + uniqueEmail() + "\"}"))
                    .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
            String email = uniqueEmail();
            register(mvc, email);
            String known = mvc.perform(json("/api/v1/auth/forgot-password", "{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
            assertThat(objectMapper.readTree(known).get("message")).isEqualTo(objectMapper.readTree(unknown).get("message"));
        }

        @Test
        void otpAllowsOnlyLimitedAttempts() throws Exception {
            String email = uniqueEmail();
            String userId = read(register(mvc, email), "$.data.user.id");
            String otp = requestOtp(email, userId);
            String wrong = otp.equals("000000") ? "111111" : "000000";
            for (int i = 0; i < 5; i++) {
                mvc.perform(json("/api/v1/auth/verify-otp", "{\"email\":\"" + email + "\",\"otp\":\"" + wrong + "\"}"))
                        .andExpect(status().isBadRequest());
            }
            mvc.perform(json("/api/v1/auth/verify-otp", "{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].message").value("Invalid or expired OTP"));
        }

        @Test
        void requestingANewOtpInvalidatesTheOldOne() throws Exception {
            String email = uniqueEmail();
            String userId = read(register(mvc, email), "$.data.user.id");
            String first = requestOtp(email, userId);
            Thread.sleep(5);
            String second = requestOtp(email, userId);
            if (!first.equals(second)) {
                mvc.perform(json("/api/v1/auth/verify-otp", "{\"email\":\"" + email + "\",\"otp\":\"" + first + "\"}"))
                        .andExpect(status().isBadRequest());
            }
            mvc.perform(json("/api/v1/auth/verify-otp", "{\"email\":\"" + email + "\",\"otp\":\"" + second + "\"}"))
                    .andExpect(status().isOk());
        }

        @Test
        void changePasswordRequiresCurrentPasswordAndSignsOutOtherSessions() throws Exception {
            String email = uniqueEmail();
            MvcResult registered = register(mvc, email);
            String token = read(registered, "$.data.token");
            String refresh = read(registered, "$.data.refreshToken");

            mvc.perform(post("/api/v1/auth/change-password").with(freshIp())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"nope\",\"newPassword\":\"N3w-passphrase\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));

            mvc.perform(post("/api/v1/auth/change-password").with(freshIp())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"x\",\"newPassword\":\"y\"}"))
                    .andExpect(status().isUnauthorized());

            mvc.perform(post("/api/v1/auth/change-password").with(freshIp())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"N3w-passphrase\"}"))
                    .andExpect(status().isOk());

            mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(json("/api/v1/auth/login", loginBody(email, "N3w-passphrase", false)))
                    .andExpect(status().isOk());
            Map<String, Object> event = objectMapper.convertValue(
                    outboxPayload(read(registered, "$.data.user.id"), "auth.password-changed").get("payload"), Map.class);
            assertThat(event).containsEntry("via", "change-password");
        }
    }
}
