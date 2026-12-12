package com.smartbill.common.web;

import com.smartbill.common.correlation.CorrelationIdFilter;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    record SampleRequest(@NotBlank String name, @Positive BigDecimal price) {
    }

    @RestController
    static class SampleController {

        @GetMapping("/items/{id}")
        String get(@PathVariable long id) {
            if (id == 1) {
                throw new ResourceNotFoundException("Item", id);
            }
            if (id == 2) {
                throw new BusinessException("Stock is insufficient");
            }
            if (id == 3) {
                throw new ValidationException("quantity", "must be a whole number");
            }
            throw new IllegalStateException("database password is hunter2");
        }

        @PostMapping("/items")
        String create(@Valid @RequestBody SampleRequest request) {
            return "ok";
        }
    }

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new SampleController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    void notFoundIsMappedTo404WithCorrelationId() throws Exception {
        mvc.perform(get("/items/1").header("X-Correlation-Id", "test-corr-0001"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-Id", "test-corr-0001"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Item not found with id 1"))
                .andExpect(jsonPath("$.correlationId").value("test-corr-0001"));
    }

    @Test
    void businessRuleIs422() throws Exception {
        mvc.perform(get("/items/2"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    void manualValidationExposesFieldErrors() throws Exception {
        mvc.perform(get("/items/3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("quantity"));
    }

    @Test
    void beanValidationErrorsAreListedPerField() throws Exception {
        mvc.perform(post("/items").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"price\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    void malformedJsonIs400() throws Exception {
        mvc.perform(post("/items").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MALFORMED_REQUEST"));
    }

    @Test
    void typeMismatchAndWrongMethodAreHandled() throws Exception {
        mvc.perform(get("/items/abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("id"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/items/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.errorCode").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unexpectedErrorsDoNotLeakDetails() throws Exception {
        mvc.perform(get("/items/9"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errorCode").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }
}
