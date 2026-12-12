package com.smartbill.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.jayway.jsonpath.JsonPath;
import com.smartbill.user.events.UserEvents;
import com.smartbill.user.messaging.UserEventsListener;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.smartbill.user.TestSupport.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserServiceIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UserEventsListener listener;
    @Autowired
    private JdbcTemplate jdbc;

    private String tenantId;
    private String ownerId;
    private String shop1;
    private String shop2;

    @BeforeEach
    void tenantWithTwoShops() {
        tenantId = UUID.randomUUID().toString();
        ownerId = UUID.randomUUID().toString();
        shop1 = UUID.randomUUID().toString();
        shop2 = UUID.randomUUID().toString();
        deliver(TestSupport.userRegistered(tenantId, ownerId));
        deliver(TestSupport.shop(UserEvents.TENANT_SHOP_CREATED, tenantId, shop1, "MAIN", true, true));
        deliver(TestSupport.shop(UserEvents.TENANT_SHOP_CREATED, tenantId, shop2, "BR01", false, true));
    }

    private void deliver(String json) {
        listener.onMessage(new ConsumerRecord<>("topic", 0, 0, "key", json));
    }

    private RequestPostProcessor owner() {
        return user(tenantId, ownerId, List.of("SHOP_OWNER"), List.of(shop1, shop2));
    }

    private List<JsonNode> outbox(String userId, String eventType) {
        return jdbc.queryForList("select payload from outbox_events where aggregate_id = ? and event_type = ? order by created_at",
                String.class, userId, eventType).stream().map(json -> {
                    try {
                        return TestSupport.MAPPER.readTree(json).get("payload");
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }).toList();
    }

    private String invite(RequestPostProcessor as, String role, String shopId) throws Exception {
        String body = mvc.perform(post("/api/v1/users").with(as).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Ravi Kumar","email":"%s@example.com","phone":"98765 11111","role":"%s","shopId":"%s"}"""
                        .formatted(UUID.randomUUID().toString().substring(0, 8), role, shopId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.id");
    }

    @Test
    void ownerGetsEveryShopWhicheverEventArrivesFirst() {
        assertThat(jdbc.queryForList("select shop_id from staff_shops where staff_id = ?", String.class, ownerId))
                .containsExactlyInAnyOrder(shop1, shop2);
        List<JsonNode> changes = outbox(ownerId, UserEvents.ACCESS_CHANGED);
        assertThat(changes).hasSize(2);
        assertThat(changes.getLast().get("shopIds")).hasSize(2);
        assertThat(changes.getLast().get("roles").get(0).asText()).isEqualTo("SHOP_OWNER");

        String otherTenant = UUID.randomUUID().toString();
        String otherOwner = UUID.randomUUID().toString();
        String otherShop = UUID.randomUUID().toString();
        String shopEvent = TestSupport.shop(UserEvents.TENANT_SHOP_CREATED, otherTenant, otherShop, "MAIN", true, true);
        deliver(shopEvent);
        deliver(TestSupport.userRegistered(otherTenant, otherOwner));
        deliver(shopEvent);
        assertThat(jdbc.queryForList("select shop_id from staff_shops where staff_id = ?", String.class, otherOwner))
                .containsExactly(otherShop);
        assertThat(outbox(otherOwner, UserEvents.ACCESS_CHANGED)).hasSize(1);
    }

    @Test
    void ownerInvitesStaffAndTheAuthServiceIsAsked() throws Exception {
        String cashier = invite(owner(), "CASHIER", shop1);
        mvc.perform(get("/api/v1/users/" + cashier).with(owner()))
                .andExpect(jsonPath("$.data.status").value("INVITED"))
                .andExpect(jsonPath("$.data.role").value("CASHIER"))
                .andExpect(jsonPath("$.data.shopId").value(shop1))
                .andExpect(jsonPath("$.data.phone").value("+919876511111"))
                .andExpect(jsonPath("$.data.active").value(false));
        JsonNode invited = outbox(cashier, UserEvents.STAFF_INVITED).getFirst();
        assertThat(invited.get("tenantId").asText()).isEqualTo(tenantId);
        assertThat(invited.get("roles").get(0).asText()).isEqualTo("CASHIER");
        assertThat(invited.get("invitedBy").asText()).isEqualTo(ownerId);

        mvc.perform(get("/api/v1/users").with(owner())).andExpect(jsonPath("$.data.total").value(2));

        mvc.perform(post("/api/v1/users").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"email\":\"x@example.com\",\"role\":\"CASHIER\",\"shopId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("shopIds"));
        for (String forbidden : List.of("SHOP_OWNER", "SUPER_ADMIN")) {
            mvc.perform(post("/api/v1/users").with(owner()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"X\",\"email\":\"y@example.com\",\"role\":\"" + forbidden + "\",\"shopId\":\"" + shop1 + "\"}"))
                    .andExpect(status().isForbidden());
        }
        String email = jdbc.queryForObject("select email from staff_members where id = ?", String.class, cashier);
        mvc.perform(post("/api/v1/users").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dup\",\"email\":\"" + email.toUpperCase() + "\",\"role\":\"CASHIER\",\"shopId\":\"" + shop1 + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void managersAreLimitedToTheirShopsAndJuniorRoles() throws Exception {
        String managerId = invite(owner(), "MANAGER", shop1);
        String cashierInShop2 = invite(owner(), "CASHIER", shop2);
        RequestPostProcessor manager = user(tenantId, managerId, List.of("MANAGER"), List.of(shop1));

        invite(manager, "CASHIER", shop1);
        mvc.perform(post("/api/v1/users").with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"email\":\"m1@example.com\",\"role\":\"MANAGER\",\"shopId\":\"" + shop1 + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/users").with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"email\":\"m2@example.com\",\"role\":\"CASHIER\",\"shopId\":\"" + shop2 + "\"}"))
                .andExpect(status().isForbidden());

        // The manager sees people sharing shop 1: themselves, the cashier they invited and the owner.
        mvc.perform(get("/api/v1/users").with(manager))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items[*].id").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem(cashierInShop2))));
        mvc.perform(delete("/api/v1/users/" + cashierInShop2).with(manager)).andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/users/" + managerId).with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shopIds\":[\"" + shop1 + "\",\"" + shop2 + "\"]}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/users/" + ownerId).with(owner())).andExpect(status().isForbidden());
    }

    @Test
    void deactivationAndReactivationArePublishedForTheAuthService() throws Exception {
        String cashier = invite(owner(), "CASHIER", shop1);
        mvc.perform(delete("/api/v1/users/" + cashier).with(owner()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DISABLED"));
        mvc.perform(post("/api/v1/users/" + cashier + "/activate").with(owner()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACTIVE"));
        List<JsonNode> changes = outbox(cashier, UserEvents.ACCESS_CHANGED);
        assertThat(changes).extracting(n -> n.get("active").asBoolean()).containsExactly(false, true);

        mvc.perform(patch("/api/v1/users/" + cashier).with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"CASHIER\",\"INVENTORY_MANAGER\"],\"shopIds\":[\"" + shop2 + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles.length()").value(2))
                .andExpect(jsonPath("$.data.shopIds[0]").value(shop2));
        assertThat(outbox(cashier, UserEvents.ACCESS_CHANGED).getLast().get("shopIds").get(0).asText()).isEqualTo(shop2);
    }

    @Test
    void invitationOutcomesFromTheAuthServiceUpdateStatus() throws Exception {
        String accepted = invite(owner(), "CASHIER", shop1);
        String rejected = invite(owner(), "ACCOUNTANT", shop1);
        deliver(TestSupport.envelope(UserEvents.AUTH_INVITATION_ACCEPTED, tenantId, accepted,
                new UserEvents.InvitationAccepted(accepted, tenantId, Instant.now())));
        deliver(TestSupport.envelope(UserEvents.AUTH_CREDENTIAL_REJECTED, tenantId, rejected,
                new UserEvents.CredentialRejected(rejected, tenantId, "EMAIL_TAKEN", Instant.now())));

        mvc.perform(get("/api/v1/users/" + accepted).with(owner())).andExpect(jsonPath("$.data.status").value("ACTIVE"));
        mvc.perform(get("/api/v1/users/" + rejected).with(owner()))
                .andExpect(jsonPath("$.data.status").value("INVITE_FAILED"))
                .andExpect(jsonPath("$.data.statusReason").value("EMAIL_TAKEN"));
        mvc.perform(post("/api/v1/users/" + rejected + "/resend-invitation").with(owner()))
                .andExpect(jsonPath("$.data.status").value("INVITED"));
        assertThat(outbox(rejected, UserEvents.STAFF_INVITED)).hasSize(2);
        mvc.perform(post("/api/v1/users/" + accepted + "/resend-invitation").with(owner()))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void deactivatedShopIsRemovedFromEveryonesAccess() throws Exception {
        String cashier = invite(owner(), "CASHIER", shop2);
        deliver(TestSupport.shop(UserEvents.TENANT_SHOP_UPDATED, tenantId, shop2, "BR01", false, false));
        assertThat(jdbc.queryForList("select shop_id from staff_shops where staff_id in (?, ?)", String.class,
                ownerId, cashier)).doesNotContain(shop2);
        assertThat(outbox(cashier, UserEvents.ACCESS_CHANGED).getLast().get("shopIds")).isEmpty();
        mvc.perform(post("/api/v1/users").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"email\":\"z@example.com\",\"role\":\"CASHIER\",\"shopId\":\"" + shop2 + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void staffCanEditOnlyTheirOwnProfile() throws Exception {
        String cashier = invite(owner(), "CASHIER", shop1);
        String other = invite(owner(), "CASHIER", shop1);
        RequestPostProcessor asCashier = user(tenantId, cashier, List.of("CASHIER"), List.of(shop1));

        mvc.perform(patch("/api/v1/users/" + cashier).with(asCashier).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ravi K.\",\"phone\":\"9123456789\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("Ravi K."));
        mvc.perform(patch("/api/v1/users/" + cashier).with(asCashier).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/users/" + other).with(asCashier).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/users").with(asCashier)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/users/me").with(asCashier)).andExpect(jsonPath("$.data.id").value(cashier));
    }

    @Test
    void tenantsCannotSeeEachOthersStaff() throws Exception {
        String cashier = invite(owner(), "CASHIER", shop1);
        String tenantB = UUID.randomUUID().toString();
        String ownerB = UUID.randomUUID().toString();
        deliver(TestSupport.userRegistered(tenantB, ownerB));
        RequestPostProcessor ownerOfB = user(tenantB, ownerB, List.of("SHOP_OWNER"), List.of());

        mvc.perform(get("/api/v1/users/" + cashier).with(ownerOfB)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/users/" + cashier).with(ownerOfB)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users").with(ownerOfB))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(ownerB));
        mvc.perform(post("/api/v1/users").with(ownerOfB).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"email\":\"q@example.com\",\"role\":\"CASHIER\",\"shopId\":\"" + shop1 + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void roleCatalogueShowsWhatTheCallerMayAssign() throws Exception {
        mvc.perform(get("/api/v1/roles").with(owner()))
                .andExpect(jsonPath("$.data[?(@.role == 'MANAGER')].assignableByYou").value(true))
                .andExpect(jsonPath("$.data[?(@.role == 'SHOP_OWNER')].assignableByYou").value(false))
                .andExpect(jsonPath("$.data[?(@.role == 'SUPER_ADMIN')]").isEmpty());
    }
}
