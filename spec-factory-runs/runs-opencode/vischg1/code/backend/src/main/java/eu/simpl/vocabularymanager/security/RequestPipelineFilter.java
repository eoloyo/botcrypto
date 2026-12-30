package eu.simpl.vocabularymanager.security;

import eu.simpl.vocabularymanager.error.ProblemException;
import eu.simpl.vocabularymanager.error.ProblemWriter;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.metrics.OperationMetrics;
import eu.simpl.vocabularymanager.security.Operation.RequestKind;
import eu.simpl.vocabularymanager.security.Operation.ResponseKind;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * The checks every call runs, in the decided order (D51, D63, D67, D126, D139, D162, D170, D172):
 * unknown method 405, firewall 400, known method on an undeclared path 405 with Allow, unknown path
 * 401/404, token 401/503, role 403, Accept 406, Content-Type 415, size 413, upload slot 503, then
 * the operation itself. Default deny: nothing is allowed unless a rule allows it (D84).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestPipelineFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestPipelineFilter.class);

    static final Set<String> KNOWN_METHODS =
            Set.of("GET", "POST", "PATCH", "DELETE", "PUT", "HEAD", "OPTIONS", "TRACE");
    static final long JSON_BODY_LIMIT = 1_048_576; // 1 MB (D110, D150)
    static final long MULTIPART_REQUEST_LIMIT = 6_291_456; // 6 MB (D76)
    /** Request target (path plus query) above this gets 414 (D158, D178). */
    static final int MAX_TARGET_LENGTH = 8192;
    /** Whole request head (target plus headers) above this gets 431 (D158, D178). */
    static final int MAX_HEAD_BYTES = 8192;

    private final OperationTable table;
    private final TokenService tokenService;
    private final UploadSlots slots;
    private final OperationMetrics metrics;
    private final ObjectMapper mapper;

    public RequestPipelineFilter(
            OperationTable table,
            TokenService tokenService,
            UploadSlots slots,
            OperationMetrics metrics,
            ObjectMapper mapper) {
        this.table = table;
        this.tokenService = tokenService;
        this.slots = slots;
        this.metrics = metrics;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            runPipeline(request, response, chain);
        } catch (ProblemException e) {
            reject(response, e);
        } catch (Exception e) {
            // D158: every answer of the backend is problem+json, also when the service itself
            // fails on an input. A client input must never produce the container's default
            // error page; the decided 500 body is written instead and the error is logged.
            log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), e);
            reject(response, Problems.internalError());
        }
    }

    private void runPipeline(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // D63, D151: negotiated responses carry Vary: Accept.
        response.setHeader("Vary", "Accept");
        String method = request.getMethod();
        String uri = request.getRequestURI();
        String path = uri.substring(request.getContextPath().length());

        // 0. Server rejections as the service answers them (D158, D178): a URL that is too
        // long gets 414, headers that are too large get 431, both problem+json. The connector
        // limits are raised (WebConfig) so these requests reach this filter.
        String query = request.getQueryString();
        int targetLength = uri.length() + (query == null ? 0 : 1 + query.length());
        if (targetLength > MAX_TARGET_LENGTH) {
            reject(response, Problems.uriTooLong());
            return;
        }
        long headBytes = targetLength + 16; // method, spaces, protocol of the request line
        for (String name : java.util.Collections.list(request.getHeaderNames())) {
            for (String value : java.util.Collections.list(request.getHeaders(name))) {
                headBytes += name.length() + value.length() + 4; // ": " and CRLF
            }
        }
        if (headBytes > MAX_HEAD_BYTES) {
            reject(response, Problems.headersTooLarge());
            return;
        }

        // 1. A method the server does not know, and TRACE, get 405 before the token (D67, D166, D172).
        if (!KNOWN_METHODS.contains(method) || method.equals("TRACE")) {
            List<Operation> matched = table.match(path);
            reject(response, Problems.methodNotAllowed(matched.isEmpty() ? null : table.allowHeader(matched)));
            return;
        }

        // 2. The firewall: encoded slash or a control character in the path (D67).
        if (firewallRefuses(uri)) {
            reject(response, Problems.firewallBadRequest());
            return;
        }

        // 3. Routing against the operation table.
        List<Operation> matched = table.match(path);
        boolean pathKnown = !matched.isEmpty();
        if (method.equals("HEAD") || method.equals("OPTIONS")) {
            if (pathKnown) {
                reject(response, Problems.methodNotAllowed(table.allowHeader(matched))); // D126
                return;
            }
        } else if (pathKnown && table.find(path, method) == null) {
            reject(response, Problems.methodNotAllowed(table.allowHeader(matched))); // D139
            return;
        }

        // 4. An unknown path: 401 without a token, 404 with one (D67, D172).
        if (!pathKnown) {
            String token = bearerToken(request);
            if (token == null) {
                reject(response, Problems.unauthorized());
                return;
            }
            try {
                tokenService.validate(token);
            } catch (ProblemException e) {
                reject(response, e);
                return;
            }
            reject(response, Problems.unknownPath());
            return;
        }

        Operation operation = table.find(path, method);
        MDC.put("operationId", operation.operationId());
        long start = System.nanoTime();
        try {
            runOperationChecks(request, response, operation, chain);
        } catch (ProblemException e) {
            reject(response, e);
        } finally {
            metrics.record(operation.operationId(), response.getStatus(), System.nanoTime() - start);
            MDC.remove("operationId");
        }
    }

    private void runOperationChecks(
            HttpServletRequest request, HttpServletResponse response, Operation operation, FilterChain chain)
            throws ServletException, IOException {
        // 5. Token and role (D16, D17). Health and the contract document are outside the rules.
        if (operation.role() != Operation.Role.PUBLIC) {
            String token = bearerToken(request);
            if (token == null) {
                throw Problems.unauthorized();
            }
            AuthContext auth = tokenService.validate(token);
            if (!tokenService.allowed(auth, operation.role())) {
                throw Problems.forbidden();
            }
            request.setAttribute(AuthContext.class.getName(), auth);
            MDC.put("userId", auth.subject());
        }

        // 6. Accept (D63, D127): after 401 and 403, before 415.
        if (!acceptOk(request, operation.responseKind())) {
            throw Problems.notAcceptable();
        }

        // 7. Content-Type (D15, D51).
        if (!contentTypeOk(request, operation.requestKind())) {
            throw Problems.unsupportedMediaType();
        }

        // 8. Size shown by the Content-Length header (D76, D110, D150, D170).
        long length = request.getContentLengthLong();
        if (operation.requestKind() == RequestKind.JSON && length > JSON_BODY_LIMIT) {
            throw Problems.payloadTooLargeRequest("The request body is larger than 1 MB.");
        }
        if (operation.requestKind() == RequestKind.MULTIPART && length > MULTIPART_REQUEST_LIMIT) {
            throw Problems.payloadTooLargeRequest("The multipart request is larger than 6 MB.");
        }

        // 9. Upload slot, before the body is read (D92, D170).
        boolean slot = false;
        if (operation.isUpload()) {
            if (!slots.tryAcquire()) {
                throw Problems.tooManyUploads();
            }
            slot = true;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            if (slot) {
                slots.release();
            }
        }
    }

    static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null) {
            return null;
        }
        if (header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = header.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }

    static boolean acceptOk(HttpServletRequest request, ResponseKind kind) {
        if (kind == ResponseKind.NONE) {
            return true;
        }
        String accept = request.getHeader("Accept");
        if (accept == null || accept.isBlank()) {
            return true;
        }
        for (String part : accept.split(",")) {
            // A media type up to its first ';' parameter. indexOf, not split: in Java
            // ";".split(";") is an empty array, and a malformed Accept like ";" must give
            // the decided 406 (D63), never a 500.
            String token = baseMediaType(part).toLowerCase();
            switch (kind) {
                case JSON -> {
                    if (token.equals("application/json")
                            || token.equals("application/problem+json")
                            || token.equals("*/*")
                            || token.equals("application/*")) {
                        return true;
                    }
                }
                case TURTLE -> {
                    if (token.equals("text/turtle") || token.equals("*/*") || token.equals("application/*")) {
                        return true;
                    }
                }
                default -> {
                    return true;
                }
            }
        }
        return false;
    }

    /** The media type of a header value, up to its first ';' parameter, trimmed. */
    static String baseMediaType(String headerValue) {
        int semi = headerValue.indexOf(';');
        return (semi < 0 ? headerValue : headerValue.substring(0, semi)).trim();
    }

    static boolean contentTypeOk(HttpServletRequest request, RequestKind kind) {
        if (kind == RequestKind.NONE) {
            return true;
        }
        String contentType = request.getContentType();
        if (contentType == null) {
            return false;
        }
        String base = baseMediaType(contentType).toLowerCase();
        return switch (kind) {
            case JSON -> base.equals("application/json");
            case MULTIPART -> base.equals("multipart/form-data");
            default -> true;
        };
    }

    static boolean firewallRefuses(String uri) {
        String lower = uri.toLowerCase();
        if (lower.contains("%2f") || lower.contains("%5c")) {
            return true;
        }
        for (int i = 0; i < uri.length(); i++) {
            char c = uri.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return true;
            }
        }
        // D67: an encoded control character in the path is refused too (for example %00, %01,
        // %7f); the request target arrives encoded, so the raw character check above is not enough.
        for (int i = 0; i + 2 < lower.length(); i++) {
            if (lower.charAt(i) == '%') {
                int hi = Character.digit(lower.charAt(i + 1), 16);
                int lo = Character.digit(lower.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    int decoded = hi * 16 + lo;
                    if (decoded < 0x20 || decoded == 0x7F) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void reject(HttpServletResponse response, ProblemException problem) throws IOException {
        if (!response.isCommitted()) {
            ProblemWriter.write(response, problem, mapper);
        }
    }
}
