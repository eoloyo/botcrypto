package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.observability.ObservabilityFilter;
import eu.simpl.vocabularymanager.observability.OperationMetrics;
import eu.simpl.vocabularymanager.security.AuthException;
import eu.simpl.vocabularymanager.security.AuthenticatedUser;
import eu.simpl.vocabularymanager.security.TokenVerifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiFilter extends OncePerRequestFilter {
  public static final String AUTH_USER_ATTRIBUTE = "authenticatedUser";
  private static final Logger log = LoggerFactory.getLogger(ApiFilter.class);
  private static final int MAX_URI_LENGTH = 8192;
  private static final int MAX_HEADER_BYTES = 8192;
  private static final String HEX = "0123456789abcdef";

  private final OperationTable table;
  private final TokenVerifier tokenVerifier;
  private final OperationMetrics metrics;
  private final ProblemWriter problemWriter;
  private final AppProperties props;
  private final Semaphore uploadSlots;

  @Value("${management.server.port:8081}")
  private int managementPort;

  public ApiFilter(
      OperationTable table,
      TokenVerifier tokenVerifier,
      OperationMetrics metrics,
      ProblemWriter problemWriter,
      AppProperties props) {
    this.table = table;
    this.tokenVerifier = tokenVerifier;
    this.metrics = metrics;
    this.problemWriter = problemWriter;
    this.props = props;
    this.uploadSlots = new Semaphore(props.uploadSlots(), true);
  }

  @Override
  protected boolean shouldNotFilterErrorDispatch() {
    return true;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (request.getLocalPort() == managementPort) {
      filterChain.doFilter(request, response);
      return;
    }
    long start = System.nanoTime();
    String operationId = null;
    boolean slotAcquired = false;
    try {
      String rawUri = request.getRequestURI();
      String queryString = request.getQueryString();
      int uriLength = rawUri.length() + (queryString == null ? 0 : queryString.length() + 1);
      if (uriLength > MAX_URI_LENGTH) {
        throw ProblemFactory.uriTooLong();
      }
      int headerBytes = 0;
      for (var names = request.getHeaderNames(); names.hasMoreElements(); ) {
        String name = names.nextElement();
        headerBytes += name.length();
        for (var values = request.getHeaders(name); values.hasMoreElements(); ) {
          headerBytes += values.nextElement().length();
        }
      }
      if (headerBytes > MAX_HEADER_BYTES) {
        throw ProblemFactory.headersTooLarge();
      }

      // D67/D172: an unknown method is refused first, on every path, before the token.
      String method = request.getMethod();
      if (!OperationTable.isKnownMethod(method) || "TRACE".equals(method)) {
        OperationTable.PathDef declared = table.declaredPath(rawUri);
        String allow = declared == null ? null : String.join(", ", declared.methods());
        throw ProblemFactory.methodNotAllowed(allow);
      }
      // D67: the firewall refuses encoded slash, backslash and control characters.
      if (hasRefusedPath(rawUri)) {
        throw ProblemFactory.badRequestNoIssues("The request path is not accepted.");
      }

      OperationTable.Match match = table.match(method, rawUri);
      if (!match.pathDeclared()) {
        AuthenticatedUser user = authenticate(request);
        request.setAttribute(AUTH_USER_ATTRIBUTE, user);
        MDC.put(ObservabilityFilter.USER_ID, user.subject());
        throw ProblemFactory.notFoundUnknownPath();
      }
      if (!match.matched()) {
        throw ProblemFactory.methodNotAllowed(match.allowHeader());
      }
      OperationTable.Operation op = match.operation();
      operationId = op.operationId();
      MDC.put(ObservabilityFilter.OPERATION_ID, operationId);
      putVocabularyMdc(match.pathVariables());

      if (op.role() != OperationTable.RoleRule.PUBLIC) {
        AuthenticatedUser user = authenticate(request);
        request.setAttribute(AUTH_USER_ATTRIBUTE, user);
        MDC.put(ObservabilityFilter.USER_ID, user.subject());
        if (op.role() == OperationTable.RoleRule.READ && !user.hasAnyRole()) {
          throw ProblemFactory.forbidden();
        }
        if (op.role() == OperationTable.RoleRule.WRITE && !user.isAdmin()) {
          throw ProblemFactory.forbidden();
        }
      }

      if (!"openapi".equals(op.operationId()) && !"openapiRoot".equals(op.operationId())) {
        checkAccept(request, op.responseKind());
        checkContentType(request, op.requestKind());
        checkContentLength(request, op.requestKind());
      }

      if (op.requestKind() == OperationTable.RequestKind.MULTIPART) {
        if (!uploadSlots.tryAcquire()) {
          throw ProblemFactory.tooManyUploads();
        }
        slotAcquired = true;
      }

      filterChain.doFilter(request, response);
    } catch (ProblemException e) {
      problemWriter.write(response, e);
    } catch (AuthException e) {
      if (e.kind() == AuthException.Kind.IDP_UNAVAILABLE) {
        problemWriter.write(response, ProblemFactory.idpUnavailable());
      } else {
        problemWriter.write(response, ProblemFactory.unauthorized());
      }
    } catch (Exception e) {
      log.error("Unhandled request failure", e);
      problemWriter.write(response, ProblemFactory.internalServerError());
    } finally {
      if (slotAcquired) {
        uploadSlots.release();
      }
      long duration = System.nanoTime() - start;
      metrics.record(operationId, response.getStatus(), duration);
      if (operationId != null) {
        log.info(
            "request completed method={} status={}", request.getMethod(), response.getStatus());
      }
      MDC.remove(ObservabilityFilter.OPERATION_ID);
      MDC.remove(ObservabilityFilter.USER_ID);
      MDC.remove(ObservabilityFilter.VOCABULARY_NAME);
      MDC.remove(ObservabilityFilter.VERSION);
    }
  }

  private static void putVocabularyMdc(Map<String, String> pathVariables) {
    String name = pathVariables.get("vocabularyName");
    if (name == null) {
      name = pathVariables.get("name");
    }
    if (name != null) {
      MDC.put(ObservabilityFilter.VOCABULARY_NAME, name);
    }
    String version = pathVariables.get("version");
    if (version != null) {
      MDC.put(ObservabilityFilter.VERSION, version);
    }
  }

  private AuthenticatedUser authenticate(HttpServletRequest request) {
    return tokenVerifier.verify(request.getHeader("Authorization"));
  }

  private static boolean hasRefusedPath(String rawUri) {
    for (int i = 0; i < rawUri.length(); i++) {
      char c = rawUri.charAt(i);
      if (c <= 0x1f || c == 0x7f) {
        return true;
      }
      if (c == '%') {
        if (i + 2 >= rawUri.length()) {
          return true;
        }
        int hi = hex(rawUri.charAt(i + 1));
        int lo = hex(rawUri.charAt(i + 2));
        if (hi < 0 || lo < 0) {
          return true;
        }
        int decoded = (hi << 4) | lo;
        if (decoded <= 0x1f || decoded == 0x7f || decoded == '/' || decoded == '\\') {
          return true;
        }
        i += 2;
      }
    }
    return false;
  }

  private static int hex(char c) {
    char lower = Character.toLowerCase(c);
    return HEX.indexOf(lower);
  }

  private void checkAccept(HttpServletRequest request, OperationTable.ResponseKind kind) {
    String accept = request.getHeader("Accept");
    if (accept == null || accept.isBlank()) {
      return;
    }
    boolean ok = false;
    for (String part : accept.split(",")) {
      String media = part.trim();
      int semi = media.indexOf(';');
      if (semi >= 0) {
        media = media.substring(0, semi).trim();
      }
      media = media.toLowerCase(Locale.ROOT);
      if (media.equals("*/*") || media.equals("application/*")) {
        ok = true;
      } else if (kind == OperationTable.ResponseKind.JSON
          && (media.equals("application/json") || media.equals("application/problem+json"))) {
        ok = true;
      } else if (kind == OperationTable.ResponseKind.TURTLE && media.equals("text/turtle")) {
        ok = true;
      }
    }
    if (!ok) {
      throw ProblemFactory.notAcceptable();
    }
  }

  private void checkContentType(HttpServletRequest request, OperationTable.RequestKind kind) {
    if (kind == OperationTable.RequestKind.NONE) {
      return;
    }
    String contentType = request.getContentType();
    if (contentType == null || contentType.isBlank()) {
      throw ProblemFactory.unsupportedMediaType();
    }
    String lower = contentType.toLowerCase(Locale.ROOT);
    if (kind == OperationTable.RequestKind.MULTIPART) {
      if (!lower.startsWith("multipart/form-data") || !lower.contains("boundary=")) {
        throw ProblemFactory.unsupportedMediaType();
      }
    } else if (kind == OperationTable.RequestKind.JSON) {
      int semi = lower.indexOf(';');
      String base = semi >= 0 ? lower.substring(0, semi).trim() : lower.trim();
      if (!base.equals("application/json")) {
        throw ProblemFactory.unsupportedMediaType();
      }
    }
  }

  private void checkContentLength(HttpServletRequest request, OperationTable.RequestKind kind) {
    long length = request.getContentLengthLong();
    if (length < 0) {
      return;
    }
    if (kind == OperationTable.RequestKind.MULTIPART && length > props.uploadMaxRequestBytes()) {
      throw ProblemFactory.payloadTooLargeRequest();
    }
    if (kind == OperationTable.RequestKind.JSON && length > props.jsonMaxBytes()) {
      throw ProblemFactory.payloadTooLargeJson();
    }
  }
}
