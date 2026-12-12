package com.smartbill.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "CONFIG_SERVER_USERNAME=test-config",
        "CONFIG_SERVER_PASSWORD=test-config-password",
        "eureka.client.enabled=false"
})
class ConfigServerApplicationTests {

    @Autowired
    private TestRestTemplate rest;

    private TestRestTemplate authed() {
        return rest.withBasicAuth("test-config", "test-config-password");
    }

    @Test
    void contextLoadsAndHealthIsPublic() {
        ResponseEntity<String> health = rest.getForEntity("/actuator/health", String.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).contains("UP");
    }

    @Test
    void configRequiresCredentials() {
        assertThat(rest.getForEntity("/auth-service/default", String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"auth-service", "tenant-service", "user-service", "product-service",
            "inventory-service", "billing-service", "customer-service", "supplier-service", "purchase-service",
            "payment-service", "expense-service", "report-service", "subscription-service",
            "notification-service", "audit-service", "api-gateway"})
    void servesConfigForEveryService(String application) {
        ResponseEntity<String> response = authed().getForEntity("/" + application + "/default", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody())
                .contains("config-repo/" + application + ".yml")
                .contains("config-repo/application.yml");
    }

    @Test
    void secretsStayAsUnresolvedPlaceholders() {
        String body = authed().getForEntity("/billing-service/default", String.class).getBody();
        assertThat(body).contains("smartbill_billing")
                .contains("${BILLING_DB_PASSWORD}")
                .contains("${BILLING_SERVICE_PORT:8086}");
    }
}
