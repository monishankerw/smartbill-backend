package com.smartbill.user;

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
                "POST /api/v1/users",
                "GET /api/v1/users",
                "GET /api/v1/users/{id}",
                "PUT /api/v1/users/{id}",
                "PATCH /api/v1/users/{id}/status",
                "GET /api/v1/users/me",
                "PUT /api/v1/users/me",
                "GET /api/v1/users/{id}/shops",
                "PUT /api/v1/users/{id}/shops",
                "GET /api/v1/users/{id}/roles",
                "PUT /api/v1/users/{id}/roles",
                "POST /api/v1/roles",
                "GET /api/v1/roles",
                "PUT /api/v1/roles/{id}",
                "DELETE /api/v1/roles/{id}",
                "GET /api/v1/permissions",
                "PUT /api/v1/roles/{id}/permissions",
                "POST /internal/v1/users/access/validate");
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
