package com.smartbill.auth;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Guards the API contract (API_CONTRACT.md): every catalog endpoint of this service is mapped with
 * exactly that HTTP method and path, and the OpenAPI document is served.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogContractTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;

    @Autowired
    private MockMvc mvc;

    static Stream<String> catalogEndpoints() {
        return Stream.of(
                "POST /api/v1/auth/register",
                "POST /api/v1/auth/login",
                "POST /api/v1/auth/logout",
                "POST /api/v1/auth/refresh",
                "POST /api/v1/auth/forgot-password",
                "POST /api/v1/auth/reset-password",
                "POST /api/v1/auth/change-password",
                "POST /api/v1/auth/send-otp",
                "POST /api/v1/auth/verify-otp",
                "POST /api/v1/auth/verify-email",
                "POST /api/v1/auth/verify-mobile",
                "GET /api/v1/auth/me",
                "GET /api/v1/auth/sessions",
                "DELETE /api/v1/auth/sessions/{id}",
                "POST /internal/v1/auth/accounts",
                "POST /internal/v1/auth/accounts/{id}/revoke-sessions");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("catalogEndpoints")
    void endpointIsMappedWithTheCatalogMethod(String endpoint) throws Exception {
        String[] parts = endpoint.split(" ");
        String path = parts[1].replaceAll("\\{[^}]+\\}", UUID.randomUUID().toString());
        MockHttpServletRequest request = new MockHttpServletRequest(parts[0], path);
        request.setRequestURI(path);
        HandlerExecutionChain chain = mapping.getHandler(request);
        assertThat(chain).as(endpoint).isNotNull();
        assertThat(chain.getHandler()).as(endpoint).isInstanceOf(HandlerMethod.class);
    }

    @Test
    void openApiDocumentIsPublished() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.paths").isNotEmpty());
    }
}
