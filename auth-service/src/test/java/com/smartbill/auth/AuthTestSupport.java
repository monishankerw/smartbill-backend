package com.smartbill.auth;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Helpers shared by the auth integration tests. */
final class AuthTestSupport {

    private static final AtomicInteger IP_COUNTER = new AtomicInteger(1);
    static final String PASSWORD = "Str0ng-passphrase";

    private AuthTestSupport() {
    }

    /** A different client IP for every request, so per-IP rate limits only bite where a test wants them. */
    static RequestPostProcessor freshIp() {
        int n = IP_COUNTER.incrementAndGet();
        String ip = "10.20." + (n / 250) + "." + (n % 250 + 1);
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    static RequestPostProcessor ip(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    static String uniqueEmail() {
        return "owner-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    static MockHttpServletRequestBuilder json(String path, String body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(body).with(freshIp());
    }

    static String registerBody(String email) {
        return """
                {"name":"Asha Verma","email":"%s","phone":"+91 98765 43210","password":"%s",
                 "businessName":"Verma Kirana Store","gstin":"27abcde1234f1z5"}""".formatted(email, PASSWORD);
    }

    static String loginBody(String email, String password, boolean remember) {
        return """
                {"email":"%s","password":"%s","remember":%s}""".formatted(email, password, remember);
    }

    static String read(MvcResult result, String path) throws Exception {
        Object value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value == null ? null : value.toString();
    }

    /** Registers a new owner and returns the response. */
    static MvcResult register(MockMvc mvc, String email) throws Exception {
        return mvc.perform(json("/api/v1/auth/register", registerBody(email))).andReturn();
    }
}
