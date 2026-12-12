package com.smartbill.discovery;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "EUREKA_USERNAME=test-eureka",
        "EUREKA_PASSWORD=test-eureka-password"
})
class DiscoveryServerApplicationTests {

    @Autowired
    private TestRestTemplate rest;

    @Test
    void contextLoadsAndHealthIsPublic() {
        ResponseEntity<String> health = rest.getForEntity("/actuator/health", String.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).contains("UP");
    }

    @Test
    void registryRequiresCredentials() {
        assertThat(rest.getForEntity("/eureka/apps", String.class).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(rest.withBasicAuth("test-eureka", "wrong").getForEntity("/eureka/apps", String.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(rest.withBasicAuth("test-eureka", "test-eureka-password").getForEntity("/eureka/apps", String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
