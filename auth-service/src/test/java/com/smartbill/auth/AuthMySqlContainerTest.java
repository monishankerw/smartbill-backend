package com.smartbill.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the Flyway migrations and Hibernate schema validation against real MySQL 8.4, then signs a
 * user up and in. Skipped automatically when Docker is not available (as on the original dev machine);
 * it runs in CI, where GitHub-hosted runners provide Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "spring.datasource.url=",
        "spring.datasource.username=",
        "spring.datasource.password="
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthMySqlContainerTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4.13")
            .withDatabaseName("smartbill_auth")
            .withUsername("smartbill_auth")
            .withPassword("test-only-password")
            .withCommand("--default-time-zone=+00:00");

    @Autowired
    private MockMvc mvc;

    @Test
    void migrationsValidateAndSignUpWorksOnMySql() throws Exception {
        String email = AuthTestSupport.uniqueEmail();
        mvc.perform(AuthTestSupport.json("/api/v1/auth/register", AuthTestSupport.registerBody(email)))
                .andExpect(status().isCreated());
        mvc.perform(AuthTestSupport.json("/api/v1/auth/login",
                        AuthTestSupport.loginBody(email, AuthTestSupport.PASSWORD, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value(email));
    }
}
