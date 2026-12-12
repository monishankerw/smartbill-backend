package com.smartbill.common.correlation;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdTest {

    @Test
    void resolveKeepsSafeIdsAndReplacesUnsafeOnes() {
        assertThat(CorrelationIdUtils.resolve("abc-123_XYZ.789")).isEqualTo("abc-123_XYZ.789");
        assertThat(CorrelationIdUtils.resolve("bad\r\nInjected: header")).isNotEqualTo("bad\r\nInjected: header")
                .matches("[0-9a-f-]{36}");
        assertThat(CorrelationIdUtils.resolve(null)).matches("[0-9a-f-]{36}");
        assertThat(CorrelationIdUtils.isValid("short")).isFalse();
        assertThat(CorrelationIdUtils.isValid("x".repeat(65))).isFalse();
    }

    @Test
    void filterPropagatesIncomingIdToMdcAndResponse() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");
        request.addHeader(CorrelationIdUtils.HEADER, "client-supplied-id-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seenInChain = new AtomicReference<>();

        new CorrelationIdFilter().doFilter(request, response,
                new MockFilterChain(new jakarta.servlet.http.HttpServlet() {
                    @Override
                    protected void service(jakarta.servlet.http.HttpServletRequest req,
                                           jakarta.servlet.http.HttpServletResponse res) {
                        seenInChain.set(MDC.get(CorrelationIdUtils.MDC_KEY));
                    }
                }));

        assertThat(seenInChain.get()).isEqualTo("client-supplied-id-1");
        assertThat(response.getHeader(CorrelationIdUtils.HEADER)).isEqualTo("client-supplied-id-1");
        assertThat(request.getAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE)).isEqualTo("client-supplied-id-1");
        assertThat(MDC.get(CorrelationIdUtils.MDC_KEY)).as("MDC is cleared after the request").isNull();
    }

    @Test
    void filterGeneratesIdWhenMissing() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        new CorrelationIdFilter().doFilter(new MockHttpServletRequest(), response, new MockFilterChain());
        assertThat(response.getHeader(CorrelationIdUtils.HEADER)).matches("[0-9a-f-]{36}");
    }
}
