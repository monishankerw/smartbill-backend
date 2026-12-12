package com.smartbill.common.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/**
 * Conventions for backend-to-backend APIs under {@code /internal/v1/**}.
 * <ul>
 *   <li>Callable only with a service token ({@code client_credentials} from the auth service,
 *       claim {@code token_use=service}): GET needs scope {@code internal.read}, every other method
 *       {@code internal.write}. User tokens are refused.</li>
 *   <li>Never routed by the public gateway; reachable only on the private network.</li>
 *   <li>The tenant a call acts for is passed in {@value #TENANT_HEADER}. It is trusted only here,
 *       because the gateway strips that header from every client request.</li>
 * </ul>
 */
public final class InternalApi {

    public static final String PATH_PREFIX = "/internal/";
    public static final String TENANT_HEADER = "X-Tenant-Id";
    public static final String SCOPE_READ = "SCOPE_internal.read";
    public static final String SCOPE_WRITE = "SCOPE_internal.write";
    public static final String TOKEN_USE_CLAIM = "token_use";
    public static final String SERVICE_TOKEN = "service";

    private InternalApi() {
    }

    /** Adds the internal-path rules; call before the catch-all rule of a service's filter chain. */
    public static void authorize(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers(HttpMethod.GET, "/internal/**").hasAuthority(SCOPE_READ)
                .requestMatchers("/internal/**").hasAuthority(SCOPE_WRITE);
    }

    public static boolean isInternalPath(String requestUri) {
        return requestUri != null && requestUri.startsWith(PATH_PREFIX);
    }
}
