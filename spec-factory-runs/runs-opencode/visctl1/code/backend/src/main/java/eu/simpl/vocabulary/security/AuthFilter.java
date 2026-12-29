package eu.simpl.vocabulary.security;

import eu.simpl.vocabulary.metrics.OperationMetrics;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.web.ProblemWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.Semaphore;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Runs the decided checks before any handler, in the decided order (D51, D63, D67, D139, D162,
 * D170): unknown method 405, TRACE 405, firewall 400, unknown path 401/404, undeclared method
 * 405 with Allow, token 401, role 403, Accept 406, media type 415, size 413, upload slot 503.
 * Default deny: a request that matches no declared operation never reaches a handler (D84).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthFilter extends OncePerRequestFilter {

    private static final Set<String> KNOWN_METHODS = Set.of("GET", "POST", "PATCH", "DELETE", "PUT", "HEAD",
            "OPTIONS", "TRACE");
    private static final long MAX_MULTIPART_BYTES = 6L * 1024 * 1024;
    private static final long MAX_JSON_BYTES = 1024 * 1024;
    /** D178: the transport limits the proxy and the container raise, the service decides itself. */
    private static final int MAX_URI_BYTES = 8192;
    private static final int MAX_HEADER_BYTES = 8192;

    private final TokenService tokenService;
    private final ProblemWriter problemWriter;
    private final OperationMetrics metrics;
    /** At most 4 create or new-version requests at the same time per instance (D92). */
    private final Semaphore uploadSlots = new Semaphore(4);

    public AuthFilter(TokenService tokenService, ProblemWriter problemWriter, OperationMetrics metrics) {
        this.tokenService = tokenService;
        this.problemWriter = problemWriter;
        this.metrics = metrics;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getDispatcherType() == jakarta.servlet.DispatcherType.ERROR;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        String operationId = null;
        boolean slotTaken = false;
        try {
            String method = request.getMethod();
            String path = request.getRequestURI();
            OperationTable.Match match = OperationTable.match(path);

            // 0. Transport rejections the proxy and the container no longer make themselves,
            // so the client sees one contract whichever layer answers (D122, D158, D178).
            if (path.length() > MAX_URI_BYTES) {
                write(response, Problems.uriTooLong());
                return;
            }
            if (headerBytes(request) > MAX_HEADER_BYTES) {
                write(response, Problems.headersTooLarge());
                return;
            }

            // 1. A method the server does not know gets 405 on every path, before the token (D172).
            if (!KNOWN_METHODS.contains(method)) {
                write(response, Problems.methodNotAllowed(match != null ? match.entry().allow() : null));
                operationId = match != null ? operationId(match, method) : null;
                return;
            }
            // 2. TRACE is refused by the backend itself, with Allow on a declared path (D166, D178).
            if ("TRACE".equals(method)) {
                write(response, Problems.methodNotAllowed(match != null ? match.entry().allow() : null));
                return;
            }
            // 3. A path the firewall refuses gets 400 (D67).
            if (firewallRefuses(path)) {
                write(response, Problems.badRequest("The request path is not acceptable."));
                return;
            }
            // 4. Unknown path: 401 without a token, 404 with one (D67, D155).
            if (match == null) {
                AuthContext context = authenticate(request, response);
                if (context != null) {
                    write(response, Problems.notFound());
                }
                return;
            }
            OperationTable.Operation operation = match.operation(method);
            // 5. A known method the path does not declare gets 405 with Allow, before the token (D139).
            if (operation == null) {
                write(response, Problems.methodNotAllowed(match.entry().allow()));
                return;
            }
            operationId = operation.id();
            MDC.put("operationId", operationId);
            if (match.name() != null) {
                MDC.put("vocabularyName", match.name());
            }
            if (match.version() != null) {
                MDC.put("version", match.version());
            }
            // 6. Public operations need no token (GET /v1/health, the OpenAPI document).
            if (operation.access() == OperationTable.Access.PUBLIC) {
                chain.doFilter(request, response);
                return;
            }
            // 7. Token (D17), then role (D16, D84).
            AuthContext context = authenticate(request, response);
            if (context == null) {
                return;
            }
            AuthContextHolder.set(context);
            boolean allowed = operation.access() == OperationTable.Access.ADMIN ? context.isAdmin()
                    : context.hasAnyRole();
            if (!allowed) {
                write(response, Problems.forbidden());
                return;
            }
            // 8. Accept (D63, D127), after 401 and 403 and before 415.
            if (!accepts(request, operation.kind())) {
                write(response, Problems.notAcceptable());
                return;
            }
            // 9. Media type 415, size 413 from Content-Length, upload slot 503 (D51, D63, D170).
            if (operation.multipart() || operation.jsonBody()) {
                if (!contentTypeMatches(request, operation.multipart())) {
                    write(response, Problems.unsupportedMediaType());
                    return;
                }
                long contentLength = request.getContentLengthLong();
                if (contentLength > 0) {
                    if (operation.multipart() && contentLength > MAX_MULTIPART_BYTES) {
                        write(response, Problems.requestTooLarge());
                        return;
                    }
                    if (operation.jsonBody() && contentLength > MAX_JSON_BYTES) {
                        write(response, Problems.jsonBodyTooLarge());
                        return;
                    }
                }
                if (operation.multipart()) {
                    if (!uploadSlots.tryAcquire()) {
                        write(response, Problems.tooManyUploads());
                        return;
                    }
                    slotTaken = true;
                }
            }
            chain.doFilter(request, response);
        } catch (ProblemException ex) {
            write(response, ex);
        } finally {
            if (slotTaken) {
                uploadSlots.release();
            }
            AuthContextHolder.clear();
            MDC.remove("operationId");
            MDC.remove("vocabularyName");
            MDC.remove("version");
            metrics.record(operationId, response.getStatus(), System.nanoTime() - start);
        }
    }

    private String operationId(OperationTable.Match match, String method) {
        OperationTable.Operation op = match.operation(method);
        return op != null ? op.id() : null;
    }

    /** Returns the context, or null when the answer was already written (401/503). */
    private static long headerBytes(HttpServletRequest request) {
        long total = 0;
        java.util.Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            total += name.length();
            java.util.Enumeration<String> values = request.getHeaders(name);
            while (values != null && values.hasMoreElements()) {
                total += values.nextElement().length();
            }
        }
        return total;
    }

    private AuthContext authenticate(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            return tokenService.authenticate(request.getHeader("Authorization"));
        } catch (ProblemException ex) {
            write(response, ex);
            return null;
        }
    }

    private void write(HttpServletResponse response, ProblemException ex) throws IOException {
        problemWriter.write(response, ex);
    }

    private static boolean firewallRefuses(String path) {
        String lower = path.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("%2f") || lower.contains("%5c") || path.indexOf('\\') >= 0) {
            return true;
        }
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) < 0x20) {
                return true;
            }
        }
        return false;
    }

    static boolean accepts(HttpServletRequest request, OperationTable.Kind kind) {
        if (kind == OperationTable.Kind.YAML) {
            return true;
        }
        String accept = request.getHeader("Accept");
        if (accept == null || accept.isBlank()) {
            return true;
        }
        Set<String> allowed = kind == OperationTable.Kind.DOWNLOAD
                ? Set.of("text/turtle", "*/*", "application/*")
                : Set.of("application/json", "application/problem+json", "*/*", "application/*");
        for (String range : accept.split(",")) {
            String mediaType = range.split(";")[0].trim().toLowerCase(java.util.Locale.ROOT);
            if (mediaType.isEmpty()) {
                continue;
            }
            boolean qZero = range.contains("q=0") && !range.contains("q=0.");
            if (qZero) {
                continue;
            }
            if (allowed.contains(mediaType)) {
                return true;
            }
        }
        return false;
    }

    static boolean contentTypeMatches(HttpServletRequest request, boolean multipart) {
        String contentType = request.getContentType();
        String bodyPresent = request.getContentLengthLong() > 0
                || request.getHeader("Transfer-Encoding") != null ? "yes" : null;
        if (contentType == null) {
            // A request with a body and no Content-Type answers 415 (API-X02).
            return bodyPresent == null;
        }
        String mediaType = contentType.split(";")[0].trim().toLowerCase(java.util.Locale.ROOT);
        return multipart ? mediaType.equals("multipart/form-data") : mediaType.equals("application/json");
    }
}
