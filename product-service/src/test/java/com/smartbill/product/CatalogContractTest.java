package com.smartbill.product;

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
                "POST /api/v1/products",
                "GET /api/v1/products",
                "GET /api/v1/products/{id}",
                "PUT /api/v1/products/{id}",
                "DELETE /api/v1/products/{id}",
                "GET /api/v1/products/search",
                "GET /api/v1/products/barcode/{barcode}",
                "GET /api/v1/products/sku/{sku}",
                "PATCH /api/v1/products/{id}/status",
                "POST /api/v1/products/import",
                "GET /api/v1/products/export",
                "POST /api/v1/products/{id}/images",
                "DELETE /api/v1/products/{id}/images/{imageId}",
                "POST /api/v1/categories",
                "GET /api/v1/categories",
                "GET /api/v1/categories/{id}",
                "PUT /api/v1/categories/{id}",
                "DELETE /api/v1/categories/{id}",
                "POST /api/v1/brands",
                "GET /api/v1/brands",
                "PUT /api/v1/brands/{id}",
                "DELETE /api/v1/brands/{id}",
                "POST /api/v1/units",
                "GET /api/v1/units",
                "PUT /api/v1/units/{id}",
                "DELETE /api/v1/units/{id}",
                "POST /internal/v1/products/batch");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("catalogEndpoints")
    void endpointIsMappedWithTheCatalogMethod(String endpoint) throws Exception {
        String[] parts = endpoint.split(" ");
        String path = parts[1].replaceAll("\\{[^}]+\\}", UUID.randomUUID().toString());
        MockHttpServletRequest request = new MockHttpServletRequest(parts[0], path);
        request.setRequestURI(path);
        request.setContentType(path.endsWith("/import") || path.endsWith("/images") ? "multipart/form-data; boundary=x"
                : "application/json");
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
