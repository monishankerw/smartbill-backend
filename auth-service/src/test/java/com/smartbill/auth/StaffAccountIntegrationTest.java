package com.smartbill.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
import com.smartbill.auth.events.AuthEvents;
import com.smartbill.auth.service.StaffEventsListener;
import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.common.outbox.EventEnvelope;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.smartbill.auth.AuthTestSupport.json;
import static com.smartbill.auth.AuthTestSupport.loginBody;
import static com.smartbill.auth.AuthTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Staff logins driven by user-service events: invitations, access changes and their guard rails. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaffAccountIntegrationTest {

    private static final String NEW_PASSWORD = "Cashier-pass1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private StaffEventsListener listener;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;

    private String tenantId;
    private String ownerId;
    private String ownerEmail;
    private final String shop1 = UUID.randomUUID().toString();
    private final String shop2 = UUID.randomUUID().toString();

    @BeforeEach
    void registerOwner() throws Exception {
        ownerEmail = AuthTestSupport.uniqueEmail();
        MvcResult registered = AuthTestSupport.register(mvc, ownerEmail);
        tenantId = read(registered, "$.data.user.tenantId");
        ownerId = read(registered, "$.data.user.id");
    }

    private String deliver(String eventType, String aggregateId, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(new EventEnvelope<>(UUID.randomUUID(), eventType, 1, tenantId,
                    "staff", aggregateId, Instant.now(), null, payload));
            listener.onMessage(new ConsumerRecord<>("smartbill.user.staff", 0, 0, aggregateId, json));
            return json;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String invite(String userId, String email, List<String> roles, List<String> shops) {
        return deliver(AuthEvents.STAFF_INVITED, userId, new AuthEvents.StaffInvited(userId, tenantId, "Ravi Kumar",
                email, "+919811111111", roles, shops, List.of(), ownerId, Instant.now()));
    }

    private void accessChanged(String userId, List<String> roles, List<String> shops, boolean active) {
        deliver(AuthEvents.ACCESS_CHANGED, userId,
                new AuthEvents.AccessChanged(userId, tenantId, roles, shops, List.of(), active, Instant.now()));
    }

    private JsonNode lastOutbox(String userId, String eventType) throws Exception {
        List<String> rows = jdbc.queryForList(
                "select payload from outbox_events where aggregate_id = ? and event_type = ? order by created_at desc",
                String.class, userId, eventType);
        assertThat(rows).as("%s for %s", eventType, userId).isNotEmpty();
        return objectMapper.readTree(rows.getFirst()).get("payload");
    }

    private String invitationToken(String userId) throws Exception {
        return lastOutbox(userId, AuthEvents.INVITATION_ISSUED).get("token").asText();
    }

    private static List<String> claimList(String token, String claim) throws Exception {
        List<String> values = SignedJWT.parse(token).getJWTClaimsSet().getStringListClaim(claim);
        return values == null ? List.of() : values;
    }

    @Test
    void invitedStaffSetAPasswordAndGetTheirRolesAndShops() throws Exception {
        String userId = UUID.randomUUID().toString();
        String email = AuthTestSupport.uniqueEmail();
        String event = invite(userId, email, List.of("CASHIER"), List.of(shop1));
        listener.onMessage(new ConsumerRecord<>("smartbill.user.staff", 0, 1, userId, event));
        assertThat(jdbc.queryForObject("select count(*) from auth_invitations where user_id = ?", Integer.class, userId))
                .as("redelivery is idempotent").isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from auth_users where id = ?", String.class, userId)).isEqualTo("INVITED");

        mvc.perform(json("/api/v1/auth/login", loginBody(email, NEW_PASSWORD, false))).andExpect(status().isUnauthorized());

        String token = invitationToken(userId);
        MvcResult accepted = mvc.perform(json("/api/v1/auth/accept-invitation",
                        "{\"token\":\"" + token + "\",\"password\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("CASHIER"))
                .andExpect(jsonPath("$.data.user.shopId").value(shop1))
                .andExpect(jsonPath("$.data.user.emailVerified").value(true))
                .andReturn();
        String accessToken = read(accepted, "$.data.token");
        assertThat(claimList(accessToken, "shop_ids")).containsExactly(shop1);
        assertThat(claimList(accessToken, "permissions")).contains("invoice:create").doesNotContain("user:manage");
        assertThat(SignedJWT.parse(accessToken).getJWTClaimsSet().getStringClaim("tenant_id")).isEqualTo(tenantId);
        assertThat(lastOutbox(userId, AuthEvents.INVITATION_ACCEPTED).get("tenantId").asText()).isEqualTo(tenantId);

        mvc.perform(json("/api/v1/auth/accept-invitation", "{\"token\":\"" + token + "\",\"password\":\"An0ther-pass\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(json("/api/v1/auth/login", loginBody(email, NEW_PASSWORD, false))).andExpect(status().isOk());
    }

    @Test
    void reInvitingRevokesTheEarlierLink() throws Exception {
        String userId = UUID.randomUUID().toString();
        String email = AuthTestSupport.uniqueEmail();
        invite(userId, email, List.of("CASHIER"), List.of(shop1));
        String first = invitationToken(userId);
        Thread.sleep(3);
        invite(userId, email, List.of("CASHIER"), List.of(shop1));
        String second = invitationToken(userId);
        assertThat(second).isNotEqualTo(first);
        mvc.perform(json("/api/v1/auth/accept-invitation", "{\"token\":\"" + first + "\",\"password\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(json("/api/v1/auth/accept-invitation", "{\"token\":\"" + second + "\",\"password\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void emailOfAnotherAccountIsRejectedBackToTheUserService() throws Exception {
        String userId = UUID.randomUUID().toString();
        invite(userId, ownerEmail, List.of("CASHIER"), List.of(shop1));
        assertThat(jdbc.queryForObject("select count(*) from auth_users where id = ?", Integer.class, userId)).isZero();
        assertThat(lastOutbox(userId, AuthEvents.CREDENTIAL_REJECTED).get("reason").asText()).isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void accessChangesReachNewTokensAndDeactivationEndsSessions() throws Exception {
        String userId = UUID.randomUUID().toString();
        String email = AuthTestSupport.uniqueEmail();
        invite(userId, email, List.of("CASHIER"), List.of(shop1));
        MvcResult session = mvc.perform(json("/api/v1/auth/accept-invitation",
                "{\"token\":\"" + invitationToken(userId) + "\",\"password\":\"" + NEW_PASSWORD + "\"}")).andReturn();
        String refresh = read(session, "$.data.refreshToken");

        accessChanged(userId, List.of("CASHIER", "INVENTORY_MANAGER"), List.of(shop1, shop2), true);
        MvcResult relogin = mvc.perform(json("/api/v1/auth/login", loginBody(email, NEW_PASSWORD, false)))
                .andExpect(status().isOk()).andReturn();
        assertThat(claimList(read(relogin, "$.data.token"), "shop_ids")).containsExactlyInAnyOrder(shop1, shop2);
        assertThat(claimList(read(relogin, "$.data.token"), "roles")).containsExactly("CASHIER", "INVENTORY_MANAGER");

        accessChanged(userId, List.of("CASHIER"), List.of(shop1), false);
        mvc.perform(json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(json("/api/v1/auth/login", loginBody(email, NEW_PASSWORD, false)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_DISABLED"));

        accessChanged(userId, List.of("CASHIER"), List.of(shop1), true);
        mvc.perform(json("/api/v1/auth/login", loginBody(email, NEW_PASSWORD, false))).andExpect(status().isOk());
    }

    @Test
    void customRolePermissionsReachTokensButPlatformPermissionsAreRefused() throws Exception {
        String userId = UUID.randomUUID().toString();
        String email = AuthTestSupport.uniqueEmail();
        deliver(AuthEvents.STAFF_INVITED, userId, new AuthEvents.StaffInvited(userId, tenantId, "Store Auditor", email,
                null, List.of(), List.of(shop1), List.of("report:read", "audit:read"), ownerId, Instant.now()));
        MvcResult session = mvc.perform(json("/api/v1/auth/accept-invitation",
                "{\"token\":\"" + invitationToken(userId) + "\",\"password\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String token = read(session, "$.data.token");
        assertThat(claimList(token, "roles")).isEmpty();
        assertThat(claimList(token, "permissions")).containsExactly("audit:read", "report:read");

        assertThatThrownBy(() -> deliver(AuthEvents.ACCESS_CHANGED, userId, new AuthEvents.AccessChanged(userId, tenantId,
                List.of(), List.of(shop1), List.of("platform:admin"), true, Instant.now())))
                .isInstanceOf(MalformedEventException.class);
    }

    @Test
    void ownerTokensPickUpShopsCreatedLater() throws Exception {
        accessChanged(ownerId, List.of("SHOP_OWNER"), List.of(shop1, shop2), true);
        MvcResult login = mvc.perform(json("/api/v1/auth/login", loginBody(ownerEmail, AuthTestSupport.PASSWORD, false)))
                .andExpect(status().isOk()).andReturn();
        assertThat(claimList(read(login, "$.data.token"), "shop_ids")).containsExactlyInAnyOrder(shop1, shop2);
        assertThat(claimList(read(login, "$.data.token"), "roles")).containsExactly("SHOP_OWNER");
    }

    @Test
    void eventsCannotEscalatePrivilegesOrCrossTenants() {
        String userId = UUID.randomUUID().toString();
        assertThatThrownBy(() -> invite(userId, AuthTestSupport.uniqueEmail(), List.of("SHOP_OWNER"), List.of(shop1)))
                .isInstanceOf(MalformedEventException.class);
        assertThatThrownBy(() -> invite(userId, AuthTestSupport.uniqueEmail(), List.of("SUPER_ADMIN"), List.of()))
                .isInstanceOf(MalformedEventException.class);
        assertThatThrownBy(() -> accessChanged(ownerId, List.of("MANAGER"), List.of(shop1), true))
                .as("an owner cannot be demoted by an event").isInstanceOf(MalformedEventException.class);

        String staff = UUID.randomUUID().toString();
        invite(staff, AuthTestSupport.uniqueEmail(), List.of("CASHIER"), List.of(shop1));
        assertThatThrownBy(() -> accessChanged(staff, List.of("SHOP_OWNER"), List.of(shop1), true))
                .isInstanceOf(MalformedEventException.class);
        String otherTenant = UUID.randomUUID().toString();
        assertThatThrownBy(() -> deliver(AuthEvents.ACCESS_CHANGED, staff, new AuthEvents.AccessChanged(staff,
                otherTenant, List.of("CASHIER"), List.of(shop1), List.of(), true, Instant.now())))
                .isInstanceOf(MalformedEventException.class);
        assertThat(jdbc.queryForList("select role from auth_user_roles where user_id = ?", String.class, staff))
                .containsExactly("CASHIER");
    }
}
