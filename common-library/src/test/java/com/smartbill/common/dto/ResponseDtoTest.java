package com.smartbill.common.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResponseDtoTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void successEnvelopeOmitsErrorFields() throws Exception {
        MDC.put(CorrelationIdUtils.MDC_KEY, "corr-12345678");
        try {
            String json = mapper.writeValueAsString(ApiResponse.success(List.of("a")));
            assertThat(json).contains("\"success\":true", "\"data\":[\"a\"]", "\"correlationId\":\"corr-12345678\"")
                    .doesNotContain("errorCode", "errors");
        } finally {
            MDC.clear();
        }
    }

    @Test
    void errorEnvelopeFallsBackToDefaultMessage() {
        ApiResponse<Void> response = ApiResponse.error(ErrorCode.RESOURCE_NOT_FOUND, null);
        assertThat(response.success()).isFalse();
        assertThat(response.message()).isEqualTo("Resource not found");
        assertThat(response.errorCode()).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(response.errors()).isNull();
        assertThat(response.timestamp()).isNotNull();
    }

    @Test
    void paginatedResponseMatchesClientShape() throws Exception {
        PaginatedResponse<String> page = PaginatedResponse.of(List.of("x", "y"), 5, 0, 2);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.hasNext()).isTrue();
        assertThat(mapper.writeValueAsString(page))
                .contains("\"items\":[\"x\",\"y\"]", "\"total\":5", "\"page\":0", "\"size\":2");
        assertThat(PaginatedResponse.of(List.of(), 0, 0, 20).hasNext()).isFalse();
        assertThatThrownBy(() -> PaginatedResponse.of(List.of(), 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaginatedResponse.of(List.of(), 0, -1, 10)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exceptionsCarryCodesAndMessages() {
        assertThat(new ResourceNotFoundException("Product", 7)).hasMessage("Product not found with id 7")
                .extracting("errorCode").isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        assertThat(new DuplicateResourceException("Customer", "phone", "98xxxxxx01").getErrorCode().status().value())
                .isEqualTo(409);
        assertThat(new BusinessException("").getMessage()).isEqualTo(ErrorCode.BUSINESS_RULE_VIOLATION.defaultMessage());
        assertThat(ErrorCode.fromStatus(504)).isEqualTo(ErrorCode.GATEWAY_TIMEOUT);
        assertThat(ErrorCode.fromStatus(502)).isEqualTo(ErrorCode.INTERNAL_ERROR);
        assertThat(ErrorCode.fromStatus(418)).isEqualTo(ErrorCode.BAD_REQUEST);
    }
}
