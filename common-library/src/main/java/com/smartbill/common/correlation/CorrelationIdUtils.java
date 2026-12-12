package com.smartbill.common.correlation;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Correlation ID conventions shared by the gateway and every service.
 * An incoming ID is accepted only if it is short and made of safe characters, so it can never
 * inject content into logs or response headers; otherwise a fresh UUID is generated.
 */
public final class CorrelationIdUtils {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";
    public static final String REQUEST_ATTRIBUTE = CorrelationIdUtils.class.getName() + ".ID";

    private static final Pattern SAFE_ID = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");

    private CorrelationIdUtils() {
    }

    public static String generate() {
        return UUID.randomUUID().toString();
    }

    public static boolean isValid(String candidate) {
        return candidate != null && SAFE_ID.matcher(candidate).matches();
    }

    /** Returns the candidate when it is safe, otherwise a newly generated ID. */
    public static String resolve(String candidate) {
        return isValid(candidate) ? candidate : generate();
    }

    /** The correlation ID bound to the current thread's logging context, or null. */
    public static String currentOrNull() {
        return MDC.get(MDC_KEY);
    }
}
