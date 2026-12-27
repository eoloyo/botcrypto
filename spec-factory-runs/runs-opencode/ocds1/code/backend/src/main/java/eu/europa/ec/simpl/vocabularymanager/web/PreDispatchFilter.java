package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.domain.AuthUser;
import eu.europa.ec.simpl.vocabularymanager.metrics.MetricsRecorder;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.security.TokenAuthenticator;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContext;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContextFactory;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PreDispatchFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(PreDispatchFilter.class);
    private static final Set<String> KNOWN_METHODS =
            Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "TRACE");
    private static final int MAX_URL_BYTES = 8192;
    private static final int MAX_HEADER_BYTES = 8192;

    private final Operations operations;
    private final TokenAuthenticator tokenAuthenticator;
    private final ProblemWriter problemWriter;
    private final MetricsRecorder metricsRecorder;
    private final VocabularyManagerProperties properties;
    private final TraceContextFactory traceContextFactory;
    private final Semaphore uploadSemaphore;

    public PreDispatchFilter(
            Operations operations,
            TokenAuthenticator tokenAuthenticator,
            ProblemWriter problemWriter,
            MetricsRecorder metricsRecorder,
            VocabularyManagerProperties properties,
            TraceContextFactory traceContextFactory) {
        this.operations = operations;
        this.tokenAuthenticator = tokenAuthenticator;
        this.problemWriter = problemWriter;
        this.metricsRecorder = metricsRecorder;
        this.properties = properties;
        this.traceContextFactory = traceContextFactory;
        this.uploadSemaphore = new Semaphore(properties.uploadSlots(), true);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long started = System.nanoTime();
        TraceContext trace =
                traceContextFactory.create(request.getHeader("traceparent"), request.getHeader("X-Correlation-Id"));
        TraceContextHolder.set(trace);
        MDC.put("traceId", trace.traceId());
        MDC.put("correlationId", trace.correlationId());
        response.setHeader("X-Correlation-Id", trace.correlationId());
        String operationId = null;
        boolean acquired = false;
        String method = request.getMethod();
        boolean head = "HEAD".equals(method);
        try {
            String rawUri = request.getRequestURI();
            if (method == null || !KNOWN_METHODS.contains(method)) {
                String allow = null;
                try {
                    String decoded = decodePath(rawUri);
                    Operations.Match match = operations.match(decoded, method);
                    if (match != null) allow = match.allow();
                } catch (RuntimeException ignored) {
                    allow = null;
                }
                operationId = "unknown";
                MDC.put("operationId", operationId);
                problemWriter.write(response, ProblemException.methodNotAllowed(allow), head);
                return;
            }
            String rawQuery = request.getQueryString();
            int urlBytes = rawUri.getBytes(StandardCharsets.UTF_8).length
                    + (rawQuery == null ? 0 : 1 + rawQuery.getBytes(StandardCharsets.UTF_8).length);
            if (urlBytes > MAX_URL_BYTES) {
                operationId = "unknown";
                MDC.put("operationId", operationId);
                problemWriter.write(response, ProblemException.uriTooLong(), head);
                return;
            }
            if (headerBytes(request) > MAX_HEADER_BYTES) {
                operationId = "unknown";
                MDC.put("operationId", operationId);
                problemWriter.write(response, ProblemException.headersTooLarge(), head);
                return;
            }
            if (dangerousPath(rawUri)) {
                operationId = "unknown";
                MDC.put("operationId", operationId);
                problemWriter.write(response, ProblemException.badRequest("The request path is not valid."), head);
                return;
            }
            String path = decodePath(rawUri);
            Operations.Match match = operations.match(path, method);
            if (match != null && match.operation() == null) {
                operationId = "unknown";
                MDC.put("operationId", operationId);
                problemWriter.write(response, ProblemException.methodNotAllowed(match.allow()), head);
                return;
            }
            if (match == null) {
                operationId = "unknown";
                MDC.put("operationId", operationId);
                if ("TRACE".equals(method)) {
                    problemWriter.write(response, ProblemException.methodNotAllowed(null), head);
                    return;
                }
                AuthUser ignoredUser = tokenAuthenticator.authenticate(request.getHeader("Authorization"));
                if (ignoredUser == null) {
                    throw ProblemException.unauthorized();
                }
                problemWriter.write(response, ProblemException.unknownPath(), head);
                return;
            }
            Operations.OperationDef operation = match.operation();
            operationId = operation.operationId();
            MDC.put("operationId", operationId);
            if (operation.role() != Operations.RoleRule.NONE) {
                AuthUser user = tokenAuthenticator.authenticate(request.getHeader("Authorization"));
                if (operation.role() == Operations.RoleRule.ADMIN) {
                    if (!user.isAdmin()) throw ProblemException.forbidden();
                } else {
                    if (!user.hasAnyRole()) throw ProblemException.forbidden();
                }
                request.setAttribute("authUser", user);
            }
            if (!acceptAcceptable(request.getHeader("Accept"), operation.responseMedia())) {
                throw ProblemException.notAcceptable();
            }
            String contentType = request.getContentType();
            if (operation.requestMedia() == Operations.RequestMedia.MULTIPART) {
                if (!isMediaType(contentType, "multipart/form-data")) {
                    throw ProblemException.unsupportedMediaType();
                }
            } else if (operation.requestMedia() == Operations.RequestMedia.JSON) {
                if (!isMediaType(contentType, "application/json")) {
                    throw ProblemException.unsupportedMediaType();
                }
            }
            long contentLength = contentLength(request);
            if (operation.requestMedia() == Operations.RequestMedia.MULTIPART
                    && contentLength > properties.maxRequestBytes()) {
                throw ProblemException.payloadTooLarge("The request body is larger than 6 MB.", null);
            }
            if (operation.requestMedia() == Operations.RequestMedia.JSON && contentLength > properties.maxJsonBytes()) {
                throw ProblemException.payloadTooLarge("The request body is larger than 1 MB.", null);
            }
            if (operation.upload()) {
                if (!uploadSemaphore.tryAcquire()) {
                    throw ProblemException.tooManyUploads();
                }
                acquired = true;
            }
            HttpServletRequest wrapped = new AcceptRequestWrapper(
                    request,
                    operation.responseMedia() == Operations.ResponseMedia.TURTLE ? "text/turtle" : "application/json");
            filterChain.doFilter(wrapped, response);
        } catch (ProblemException exception) {
            if (operationId == null) {
                operationId = "unknown";
                MDC.put("operationId", operationId);
            }
            problemWriter.write(response, exception, head);
        } catch (Exception exception) {
            log.error("Unexpected request failure for {} {}", request.getMethod(), request.getRequestURI(), exception);
            operationId = operationId == null ? "unknown" : operationId;
            problemWriter.write(response, ProblemException.internalError(), head);
        } finally {
            metricsRecorder.record(operationId, response.getStatus(), System.nanoTime() - started);
            if (acquired) uploadSemaphore.release();
            TraceContextHolder.clear();
            MDC.remove("operationId");
            MDC.remove("traceId");
            MDC.remove("correlationId");
            MDC.remove("vocabularyName");
            MDC.remove("version");
        }
    }

    private String decodePath(String rawUri) {
        String[] parts = rawUri.split("/", -1);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) builder.append('/');
            builder.append(QuerySupport.percentDecode(parts[i]));
        }
        return builder.toString();
    }

    private boolean dangerousPath(String rawUri) {
        String lower = rawUri.toLowerCase(Locale.ROOT);
        if (lower.contains("%2f") || lower.contains("%5c")) return true;
        for (int i = 0; i < rawUri.length(); i++) {
            char c = rawUri.charAt(i);
            if (c < 0x20 || c == 0x7f) return true;
        }
        for (int i = 0; i + 2 < lower.length(); i++) {
            if (lower.charAt(i) == '%'
                    && Character.digit(lower.charAt(i + 1), 16) >= 0
                    && Character.digit(lower.charAt(i + 2), 16) >= 0) {
                int value = Integer.parseInt(lower.substring(i + 1, i + 3), 16);
                if (value <= 0x1f || value == 0x7f) return true;
            }
        }
        return false;
    }

    private long headerBytes(HttpServletRequest request) {
        long total = 0;
        Enumeration<String> names = request.getHeaderNames();
        if (names == null) return 0;
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            total += name == null ? 0 : name.length();
            Enumeration<String> values = request.getHeaders(name);
            while (values != null && values.hasMoreElements()) {
                String value = values.nextElement();
                total += value == null ? 0 : value.length();
            }
        }
        return total;
    }

    private boolean isMediaType(String header, String expected) {
        if (header == null) return false;
        int semicolon = header.indexOf(';');
        String base = semicolon >= 0 ? header.substring(0, semicolon) : header;
        return expected.equalsIgnoreCase(base.trim());
    }

    private long contentLength(HttpServletRequest request) {
        String header = request.getHeader("Content-Length");
        if (header == null || header.isBlank()) return -1;
        try {
            return Long.parseLong(header.trim());
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private boolean acceptAcceptable(String accept, Operations.ResponseMedia media) {
        if (accept == null || accept.isBlank()) return true;
        for (String part : accept.split(",")) {
            String range = part.trim();
            if (range.isEmpty()) continue;
            String[] pieces = range.split(";");
            String type = pieces[0].trim().toLowerCase(Locale.ROOT);
            boolean zeroQuality = false;
            for (int i = 1; i < pieces.length; i++) {
                String param = pieces[i].trim();
                if (param.startsWith("q=")) {
                    try {
                        if (Double.parseDouble(param.substring(2).trim()) == 0.0) {
                            zeroQuality = true;
                        }
                    } catch (NumberFormatException ignored) {
                        // An unparseable quality is treated as normal.
                    }
                }
            }
            if (zeroQuality) continue;
            if (type.equals("*/*") || type.equals("application/*")) return true;
            if (media == Operations.ResponseMedia.JSON
                    && (type.equals("application/json") || type.equals("application/problem+json"))) {
                return true;
            }
            if (media == Operations.ResponseMedia.TURTLE && type.equals("text/turtle")) {
                return true;
            }
        }
        return false;
    }

    private static final class AcceptRequestWrapper extends HttpServletRequestWrapper {
        private final String accept;

        private AcceptRequestWrapper(HttpServletRequest request, String accept) {
            super(request);
            this.accept = accept;
        }

        @Override
        public String getHeader(String name) {
            if ("Accept".equalsIgnoreCase(name)) return accept;
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if ("Accept".equalsIgnoreCase(name)) {
                return Collections.enumeration(List.of(accept));
            }
            return super.getHeaders(name);
        }
    }
}
