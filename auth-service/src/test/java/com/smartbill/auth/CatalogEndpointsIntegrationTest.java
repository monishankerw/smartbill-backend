package com.smartbill.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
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
import java.util.UUID;

import static com.smartbill.auth.AuthTestSupport.PASSWORD;
import static com.smartbill.auth.AuthTestSupport.freshIp;
import static com.smartbill.auth.AuthTestSupport.json;
import static com.smartbill.auth.AuthTestSupport.loginBody;
import static com.smartbill.auth.AuthTestSupport.read;
import static com.smartbill.auth.AuthTestSupport.register;
import static com.smartbill.auth.AuthTestSupport.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Endpoints added to match the API catalog: OTP verification, sessions, internal accounts, owner shop. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogEndpointsIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private JsonNode lastOutboxPayload(String userId, String eventType) throws Exception {
        List<String> rows = jdbc.queryForList(
                "select payload from outbox_events where aggregate_id = ? and event_type = ? order by created_at desc",
                String.class, userId, eventType);
        assertThat(rows).isNotEmpty();
        return objectMapper.readTree(rows.getFirst()).get("payload");
    }

    private String serviceToken(String scope) throws Exception {
        MvcResult result = mvc.perform(post("/oauth2/token")
                        .header(HttpHeaders.AUTHORIZATION, "Basic " + Base64.getEncoder()
                                .encodeToString("smartbill-internal:test-internal-secret".getBytes()))
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "client_credentials").param("scope", scope))
                .andExpect(status().isOk()).andReturn();
        return read(result, "$.access_token");
    }

    @Test
    void newOwnerTokenAlreadyGrantsThePrimaryShopAnnouncedInTheEvent() throws Exception {
        MvcResult registered = register(mvc, uniqueEmail());
        String userId = read(registered, "$.data.user.id");
        String primaryShopId = lastOutboxPayload(userId, "auth.user-registered").get("primaryShopId").asText();
        assertThat(primaryShopId).hasSize(36);
        assertThat(SignedJWT.parse(read(registered, "$.data.token")).getJWTClaimsSet().getStringListClaim("shop_ids"))
                .containsExactly(primaryShopId);
        assertThat(read(registered, "$.data.user.shopId")).isEqualTo(primaryShopId);
    }

    @Test
    void sessionsAreListedWithTheCurrentOneAndCanBeRevoked() throws Exception {
        String email = uniqueEmail();
        MvcResult first = register(mvc, email);
        MvcResult second = mvc.perform(json("/api/v1/auth/login", loginBody(email, PASSWORD, true))
                        .header(HttpHeaders.USER_AGENT, "SmartBill-POS/1.0"))
                .andExpect(status().isOk()).andReturn();
        String token = read(second, "$.data.token");
        String currentSid = SignedJWT.parse(token).getJWTClaimsSet().getStringClaim("sid");
        String firstSid = SignedJWT.parse(read(first, "$.data.token")).getJWTClaimsSet().getStringClaim("sid");

        mvc.perform(get("/api/v1/auth/sessions").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[?(@.id == '" + currentSid + "')].current").value(true))
                .andExpect(jsonPath("$.data[?(@.id == '" + currentSid + "')].userAgent").value("SmartBill-POS/1.0"))
                .andExpect(jsonPath("$.data[?(@.id == '" + firstSid + "')].current").value(false));

        mvc.perform(delete("/api/v1/auth/sessions/" + firstSid).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + read(first, "$.data.refreshToken") + "\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/sessions").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.data.length()").value(1));

        String otherUserToken = read(register(mvc, uniqueEmail()), "$.data.token");
        mvc.perform(delete("/api/v1/auth/sessions/" + currentSid).header(HttpHeaders.AUTHORIZATION, bearer(otherUserToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void emailAndMobileAreVerifiedWithOtps() throws Exception {
        MvcResult registered = register(mvc, uniqueEmail());
        String token = read(registered, "$.data.token");
        String userId = read(registered, "$.data.user.id");

        mvc.perform(post("/api/v1/auth/send-otp").with(freshIp()).header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"EMAIL_VERIFICATION\"}"))
                .andExpect(status().isAccepted());
        JsonNode emailOtp = lastOutboxPayload(userId, "auth.otp-requested");
        assertThat(emailOtp.get("channel").asText()).isEqualTo("EMAIL");
        mvc.perform(post("/api/v1/auth/verify-email").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"otp\":\"000000\"}"))
                .andExpect(emailOtp.get("otp").asText().equals("000000") ? status().isOk() : status().isBadRequest());
        mvc.perform(post("/api/v1/auth/verify-email").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"otp\":\"" + emailOtp.get("otp").asText() + "\"}"));
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.data.emailVerified").value(true));
        mvc.perform(post("/api/v1/auth/send-otp").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"EMAIL_VERIFICATION\"}"))
                .andExpect(status().isUnprocessableEntity());

        mvc.perform(post("/api/v1/auth/send-otp").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"MOBILE_VERIFICATION\"}"))
                .andExpect(status().isAccepted());
        JsonNode smsOtp = lastOutboxPayload(userId, "auth.otp-requested");
        assertThat(smsOtp.get("channel").asText()).isEqualTo("SMS");
        assertThat(smsOtp.get("destination").asText()).isEqualTo("+919876543210");
        mvc.perform(post("/api/v1/auth/verify-mobile").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"otp\":\"" + smsOtp.get("otp").asText() + "\"}"))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select mobile_verified from auth_users where id = ?", Boolean.class, userId)).isTrue();

        mvc.perform(post("/api/v1/auth/send-otp").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"EMAIL_VERIFICATION\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void internalAccountApiNeedsAServiceTokenAndTheTenantHeader() throws Exception {
        MvcResult owner = register(mvc, uniqueEmail());
        String tenantId = read(owner, "$.data.user.tenantId");
        String userId = UUID.randomUUID().toString();
        String body = """
                {"userId":"%s","name":"Meera","email":"%s","roles":["CASHIER"],"shopIds":["shop-1"]}"""
                .formatted(userId, uniqueEmail());

        mvc.perform(post("/internal/v1/auth/accounts").header(HttpHeaders.AUTHORIZATION, bearer(read(owner, "$.data.token")))
                        .header("X-Tenant-Id", tenantId).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post("/internal/v1/auth/accounts").header(HttpHeaders.AUTHORIZATION, bearer(serviceToken("internal.read")))
                        .header("X-Tenant-Id", tenantId).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        String writeToken = serviceToken("internal.write");
        mvc.perform(post("/internal/v1/auth/accounts").header(HttpHeaders.AUTHORIZATION, bearer(writeToken))
                        .header("X-Tenant-Id", tenantId).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.outcome").value("CREATED"));
        assertThat(jdbc.queryForObject("select tenant_id from auth_users where id = ?", String.class, userId)).isEqualTo(tenantId);
        mvc.perform(post("/internal/v1/auth/accounts").header(HttpHeaders.AUTHORIZATION, bearer(writeToken))
                        .header("X-Tenant-Id", tenantId).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("REISSUED"));

        String ownerId = read(owner, "$.data.user.id");
        mvc.perform(post("/internal/v1/auth/accounts/" + ownerId + "/revoke-sessions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(writeToken)).header("X-Tenant-Id", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/internal/v1/auth/accounts/" + ownerId + "/revoke-sessions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(writeToken)).header("X-Tenant-Id", tenantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revoked").value(1));
        mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + read(owner, "$.data.refreshToken") + "\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(writeToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void errorEnvelopeMatchesTheCatalog() throws Exception {
        mvc.perform(get("/api/v1/auth/me").header("X-Request-Id", "req-catalog-0001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.requestId").value("req-catalog-0001"))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
