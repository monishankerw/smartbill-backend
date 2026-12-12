package com.smartbill.tenant;

import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.tenant.messaging.AuthEventsListener;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static com.smartbill.tenant.TestSupport.owner;
import static com.smartbill.tenant.TestSupport.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantServiceIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AuthEventsListener listener;
    @Autowired
    private JdbcTemplate jdbc;

    private TestSupport.Fixture registered() {
        TestSupport.Fixture f = new TestSupport.Fixture();
        deliver(TestSupport.userRegisteredJson(f.tenantId, f.ownerId, "Verma Kirana Store", "27ABCDE1234F1Z5"));
        return f;
    }

    private void deliver(String json) {
        listener.onMessage(new ConsumerRecord<>("smartbill.auth.user-registered", 0, 0, "key", json));
    }

    private String primaryShopId(TestSupport.Fixture f) {
        return jdbc.queryForObject("select id from shops where tenant_id = ? and is_primary = true", String.class, f.tenantId);
    }

    private String createBranch(TestSupport.Fixture f, String name) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/shops").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","address":"12 MG Road","city":"Pune","state":"Maharashtra","pincode":"411001"}"""
                                .formatted(name)))
                .andExpect(status().isCreated()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
    }

    @Test
    void registrationEventCreatesTenantAndPrimaryShopExactlyOnce() {
        TestSupport.Fixture f = new TestSupport.Fixture();
        String event = TestSupport.userRegisteredJson(f.tenantId, f.ownerId, "Verma Kirana Store", "27ABCDE1234F1Z5");
        deliver(event);
        deliver(event);

        assertThat(jdbc.queryForObject("select count(*) from tenants where id = ?", Integer.class, f.tenantId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from shops where tenant_id = ?", Integer.class, f.tenantId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select state_code from tenants where id = ?", String.class, f.tenantId)).isEqualTo("27");
        String announced = com.jayway.jsonpath.JsonPath.read(event, "$.payload.primaryShopId");
        assertThat(primaryShopId(f)).as("primary shop uses the ID already in the owner's token").isEqualTo(announced);
        assertThat(jdbc.queryForList("select event_type from outbox_events where tenant_id = ? order by created_at",
                String.class, f.tenantId)).containsExactly("tenant.tenant-created", "tenant.shop-created");
        assertThat(jdbc.queryForObject("select topic from outbox_events where tenant_id = ? and event_type = 'tenant.shop-created'",
                String.class, f.tenantId)).isEqualTo("smartbill.tenant.shops");
    }

    @Test
    void malformedEventsAreRejectedForTheDeadLetterTopic() {
        assertThatThrownBy(() -> deliver("{not json")).isInstanceOf(MalformedEventException.class);
        String mismatched = TestSupport.userRegisteredJson(UUID.randomUUID().toString(), UUID.randomUUID().toString(), " ", null);
        assertThatThrownBy(() -> deliver(mismatched)).isInstanceOf(MalformedEventException.class);
    }

    @Test
    void ownerSeesTheirTenantAndPrimaryShop() throws Exception {
        TestSupport.Fixture f = registered();
        mvc.perform(get("/api/v1/tenants/me").with(owner(f)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(f.tenantId))
                .andExpect(jsonPath("$.data.businessName").value("Verma Kirana Store"))
                .andExpect(jsonPath("$.data.onboardingStatus").value("IN_PROGRESS"));
        mvc.perform(get("/api/v1/shops").with(owner(f)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].isPrimary").value(true))
                .andExpect(jsonPath("$.data.items[0].code").value("MAIN"))
                .andExpect(jsonPath("$.data.items[0].stateCode").value("27"))
                .andExpect(jsonPath("$.data.items[0].managerName").value("Asha Verma"));
    }

    @Test
    void ownerManagesBranches() throws Exception {
        TestSupport.Fixture f = registered();
        String branch = createBranch(f, "Pune Branch");
        mvc.perform(get("/api/v1/shops/" + branch).with(owner(f)))
                .andExpect(jsonPath("$.data.code").value("BR01"))
                .andExpect(jsonPath("$.data.stateCode").value("27"))
                .andExpect(jsonPath("$.data.isPrimary").value(false));

        mvc.perform(post("/api/v1/shops").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Copy\",\"code\":\"BR01\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/shops").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nowhere\",\"state\":\"Atlantis\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("state"));

        mvc.perform(put("/api/v1/shops/" + branch).with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Pune Branch\",\"managerName\":\"Ravi\",\"gstin\":\"29ABCDE1234F1Z5\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.managerName").value("Ravi"))
                .andExpect(jsonPath("$.data.stateCode").value("29"))
                .andExpect(jsonPath("$.data.name").value("Pune Branch"));

        String primary = primaryShopId(f);
        mvc.perform(patch("/api/v1/shops/" + primary + "/status").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"INACTIVE\"}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/v1/shops/" + branch).with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Pune Branch\",\"code\":\"XX99\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("code"));
        mvc.perform(post("/api/v1/shops/" + branch + "/primary").with(owner(f)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.isPrimary").value(true));
        assertThat(primaryShopId(f)).isEqualTo(branch);
        mvc.perform(patch("/api/v1/shops/" + primary + "/status").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));
        mvc.perform(get("/api/v1/shops?active=true").with(owner(f))).andExpect(jsonPath("$.data.total").value(1));
        assertThat(jdbc.queryForObject(
                "select count(*) from outbox_events where tenant_id = ? and event_type = 'tenant.shop-updated'",
                Integer.class, f.tenantId)).isEqualTo(4);
    }

    @Test
    void staffSeeOnlyTheirShopsAndCannotManageThem() throws Exception {
        TestSupport.Fixture f = registered();
        String branch = createBranch(f, "Counter 2");
        String primary = primaryShopId(f);
        var cashier = user(f.tenantId, UUID.randomUUID().toString(), List.of("CASHIER"), List.of(branch));

        mvc.perform(get("/api/v1/shops").with(cashier))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(branch));
        mvc.perform(get("/api/v1/shops/" + primary).with(cashier))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("SHOP_ACCESS_DENIED"));
        mvc.perform(post("/api/v1/shops").with(cashier).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/shops/" + branch).with(cashier).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());

        var manager = user(f.tenantId, UUID.randomUUID().toString(), List.of("MANAGER"), List.of(branch));
        mvc.perform(put("/api/v1/shops/" + branch).with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Counter 2\",\"phone\":\"+919812345678\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/shops/" + primary).with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"phone\":\"+919812345678\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/shops/" + branch + "/status").with(manager).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"INACTIVE\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/shops/" + branch + "/profile").with(cashier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.businessName").value("Verma Kirana Store"))
                .andExpect(jsonPath("$.data.gstin").value("27ABCDE1234F1Z5"))
                .andExpect(jsonPath("$.data.shopName").value("Counter 2"));
        mvc.perform(get("/api/v1/shops/" + primary + "/profile").with(cashier)).andExpect(status().isForbidden());
    }

    @Test
    void tenantsAreIsolatedFromEachOther() throws Exception {
        TestSupport.Fixture a = registered();
        TestSupport.Fixture b = registered();
        String shopOfA = primaryShopId(a);

        mvc.perform(get("/api/v1/shops/" + shopOfA).with(owner(b)))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/shops/" + shopOfA).with(owner(b)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenants/" + a.tenantId).with(owner(b))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenants/" + b.tenantId).with(owner(b))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/shops").with(owner(b)))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(primaryShopId(b)));
        // A forged X-Shop-Id pointing at another tenant's shop is refused before any controller runs.
        mvc.perform(get("/api/v1/shops").with(user(b.tenantId, b.ownerId, List.of("MANAGER"), List.of(primaryShopId(b))))
                        .header("X-Shop-Id", shopOfA))
                .andExpect(status().isForbidden());
        // A client-supplied X-Tenant-Id is ignored: the token decides.
        mvc.perform(get("/api/v1/tenants/me").with(owner(b)).header("X-Tenant-Id", a.tenantId))
                .andExpect(jsonPath("$.data.id").value(b.tenantId));
        assertThat(jdbc.queryForObject("select name from shops where id = ?", String.class, shopOfA))
                .isEqualTo("Verma Kirana Store");
    }

    @Test
    void settingsAreValidatedAndScopedToTheTenant() throws Exception {
        TestSupport.Fixture f = registered();
        TestSupport.Fixture other = registered();

        mvc.perform(get("/api/v1/settings/tax").with(owner(f)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.defaultTaxRate").value(18));
        mvc.perform(put("/api/v1/settings/tax").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gstRegistered\":true,\"pricesIncludeTax\":false,\"defaultTaxRate\":40,\"defaultSupply\":\"SOMEWHERE\",\"enableCess\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2));
        mvc.perform(put("/api/v1/settings/tax").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gstRegistered\":true,\"pricesIncludeTax\":false,\"defaultTaxRate\":5,\"defaultSupply\":\"INTRA_STATE\",\"enableCess\":false}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/settings/tax").with(owner(f))).andExpect(jsonPath("$.data.defaultTaxRate").value(5));
        mvc.perform(get("/api/v1/settings/invoice").with(owner(f))).andExpect(jsonPath("$.data.invoicePrefix").value("INV"));
        mvc.perform(get("/api/v1/settings/business").with(owner(f)))
                .andExpect(jsonPath("$.data.businessName").value("Verma Kirana Store"));
        mvc.perform(get("/api/v1/settings/tax").with(owner(other)))
                .andExpect(jsonPath("$.data.defaultTaxRate").value(18));

        // Payment and notification settings belong to other services; this one does not serve them.
        mvc.perform(get("/api/v1/settings/payment").with(owner(f))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/settings/unknown").with(owner(f))).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/settings/tax").with(user(f.tenantId, UUID.randomUUID().toString(), List.of("CASHIER"), List.of()))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onboardingCompletesOnlyWhenEverySetupStepIsDone() throws Exception {
        TestSupport.Fixture f = registered();
        mvc.perform(post("/api/v1/tenants/me/onboarding/complete").with(owner(f)))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/tenants/me/onboarding").with(owner(f)))
                .andExpect(jsonPath("$.data.readyToComplete").value(false))
                .andExpect(jsonPath("$.data.steps.length()").value(4));

        mvc.perform(put("/api/v1/tenants/me").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessName":"Verma Kirana Store","phone":"+919876543210","email":"asha@example.com",
                                 "address":"1 Station Rd","city":"Bengaluru","state":"Karnataka","pincode":"560001"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stateCode").value("29"));
        mvc.perform(put("/api/v1/shops/" + primaryShopId(f)).with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Main\",\"address\":\"1 Station Rd\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\",\"pincode\":\"560001\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/settings/tax").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gstRegistered\":true,\"pricesIncludeTax\":true,\"defaultTaxRate\":18,\"defaultSupply\":\"INTRA_STATE\",\"enableCess\":false}"));
        mvc.perform(put("/api/v1/settings/invoice").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"invoicePrefix\":\"VKS\",\"posPrefix\":\"POS\",\"nextNumber\":1,\"dueDays\":0,\"showHsn\":true,\"showLogo\":false,\"terms\":\"\",\"footerNote\":\"\",\"paperSize\":\"THERMAL_80\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/tenants/me/onboarding/complete").with(owner(f)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        assertThat(jdbc.queryForList("select event_type from outbox_events where tenant_id = ?", String.class, f.tenantId))
                .contains("tenant.profile-updated", "tenant.onboarding-completed");
    }

    @Test
    void platformAdminListsAllTenantsButOwnersCannot() throws Exception {
        registered();
        registered();
        mvc.perform(get("/api/v1/tenants").with(user(null, "root", List.of("SUPER_ADMIN"), List.of())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
        TestSupport.Fixture f = registered();
        mvc.perform(get("/api/v1/tenants").with(owner(f))).andExpect(status().isForbidden());
        var admin = user(null, "root", List.of("SUPER_ADMIN"), List.of());
        mvc.perform(get("/api/v1/tenants/" + f.tenantId).with(admin)).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/tenants/" + f.tenantId + "/status").with(owner(f)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SUSPENDED\"}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/tenants/" + f.tenantId + "/status").with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUSPENDED\",\"reason\":\"Unpaid\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("SUSPENDED"));
        assertThat(jdbc.queryForList("select event_type from outbox_events where tenant_id = ?", String.class, f.tenantId))
                .contains("tenant.status-changed");
    }

    @Test
    void internalEndpointsServeOnlyServiceTokensAndScopeByTheTenantHeader() throws Exception {
        TestSupport.Fixture f = registered();
        String shop = primaryShopId(f);
        mvc.perform(get("/internal/v1/shops/" + shop).with(owner(f)).header("X-Tenant-Id", f.tenantId))
                .andExpect(status().isForbidden());
        mvc.perform(get("/internal/v1/shops/" + shop).with(TestSupport.service("internal.read")).header("X-Tenant-Id", f.tenantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value(f.tenantId))
                .andExpect(jsonPath("$.data.stateCode").value("27"));
        mvc.perform(get("/internal/v1/shops/" + shop).with(TestSupport.service("internal.read"))
                        .header("X-Tenant-Id", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/internal/v1/tenants/" + f.tenantId + "/status").with(TestSupport.service("internal.read")))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.onboardingStatus").value("IN_PROGRESS"));
        mvc.perform(get("/api/v1/shops").with(TestSupport.service("internal.read")).header("X-Tenant-Id", f.tenantId))
                .andExpect(status().isForbidden());

        String tenantId = UUID.randomUUID().toString();
        String shopId = UUID.randomUUID().toString();
        String body = """
                {"tenantId":"%s","ownerUserId":"%s","ownerName":"Owner","businessName":"Direct Mart","primaryShopId":"%s"}"""
                .formatted(tenantId, UUID.randomUUID(), shopId);
        mvc.perform(post("/internal/v1/tenants").with(TestSupport.service("internal.read")).header("X-Tenant-Id", tenantId)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/internal/v1/tenants").with(TestSupport.service("internal.write")).header("X-Tenant-Id", tenantId)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mvc.perform(post("/internal/v1/tenants").with(TestSupport.service("internal.write")).header("X-Tenant-Id", tenantId)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(post("/internal/v1/tenants").with(TestSupport.service("internal.write"))
                        .header("X-Tenant-Id", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select id from shops where tenant_id = ?", String.class, tenantId)).isEqualTo(shopId);
    }

    @Test
    void requestsWithoutTokenAreRejected() throws Exception {
        mvc.perform(get("/api/v1/shops"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }
}
