package eu.simpl.vocabularymanager.trace;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * W3C trace context and the correlation id (D86): read them, create them when absent, return
 * X-Correlation-Id, write both in every log line and forward them on calls to the store and the
 * identity provider. NO_TRACING_BACKEND: no tracing backend is part of the build.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceContextFilter extends OncePerRequestFilter {

    private static final Pattern TRACEPARENT = Pattern.compile("^[0-9a-f]{2}-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String traceparent = request.getHeader("traceparent");
        String traceId;
        String spanId;
        if (traceparent != null && valid(traceparent)) {
            String[] parts = traceparent.split("-");
            traceId = parts[1];
            spanId = parts[2];
        } else {
            traceId = randomHex(16);
            spanId = randomHex(8);
        }
        String correlationId = request.getHeader("X-Correlation-Id");
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        String newTraceparent = "00-" + traceId + "-" + spanId + "-01";
        MDC.put("traceId", traceId);
        MDC.put("correlationId", correlationId);
        MDC.put("traceparent", newTraceparent);
        response.setHeader("X-Correlation-Id", correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("traceId");
            MDC.remove("correlationId");
            MDC.remove("traceparent");
            MDC.remove("operationId");
            MDC.remove("vocabularyName");
            MDC.remove("version");
            MDC.remove("userId");
        }
    }

    static boolean valid(String traceparent) {
        if (!TRACEPARENT.matcher(traceparent).matches()) {
            return false;
        }
        String[] parts = traceparent.split("-");
        if (parts[0].equals("ff")) {
            return false;
        }
        return !parts[1].equals("00000000000000000000000000000000") && !parts[2].equals("0000000000000000");
    }

    private static String randomHex(int bytes) {
        byte[] buf = new byte[bytes];
        RANDOM.nextBytes(buf);
        StringBuilder sb = new StringBuilder(bytes * 2);
        for (byte b : buf) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
