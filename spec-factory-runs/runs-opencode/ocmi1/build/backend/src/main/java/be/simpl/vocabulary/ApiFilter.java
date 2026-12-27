package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.RequestContext;
import be.simpl.vocabulary.Operations.Match;
import be.simpl.vocabulary.Operations.Operation;
import be.simpl.vocabulary.Operations.ResponseKind;
import be.simpl.vocabulary.Operations.Route;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ApiFilter extends OncePerRequestFilter {
  private static final Set<String> KNOWN_METHODS =
      Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS", "TRACE");
  private static final List<Integer> STATUSES =
      List.of(400, 401, 403, 404, 405, 406, 409, 413, 414, 415, 431, 500, 503);
  private static final Pattern TRACE_PARENT =
      Pattern.compile("^00-([0-9a-f]{32})-([0-9a-f]{16})-([0-9a-f]{2})$");

  private final Operations operations;
  private final TokenService tokenService;
  private final ObjectMapper objectMapper;
  private final MeterRegistry meterRegistry;
  private final Tracer tracer;
  private final Semaphore uploadSlots = new Semaphore(4);
  private final int managementPort;

  public ApiFilter(
      Operations operations,
      TokenService tokenService,
      ObjectMapper objectMapper,
      MeterRegistry meterRegistry,
      Tracer tracer,
      @Value("${management.server.port:8081}") int managementPort) {
    this.operations = operations;
    this.tokenService = tokenService;
    this.objectMapper = objectMapper;
    this.meterRegistry = meterRegistry;
    this.tracer = tracer;
    this.managementPort = managementPort;
    for (Route route : operations.routes()) {
      for (Operation operation : route.operations().values()) {
        Counter.builder("vocabulary.requests")
            .tag("operation", operation.id())
            .register(meterRegistry);
        Timer.builder("vocabulary.duration")
            .tag("operation", operation.id())
            .register(meterRegistry);
        for (int status : STATUSES) {
          Counter.builder("vocabulary.errors")
              .tag("operation", operation.id())
              .tag("status", Integer.toString(status))
              .register(meterRegistry);
        }
      }
    }
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return request.getLocalPort() == managementPort;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    long started = System.nanoTime();
    String operationId = "unknown";
    boolean upload = false;
    StrictRequestWrapper wrapped = new StrictRequestWrapper(request);
    String correlationId = correlationId(request);
    response.setHeader("X-Correlation-Id", correlationId);
    MDC.put("correlationId", correlationId);
    MDC.put("operationId", operationId);
    MDC.put("traceId", "none");
    Span span = startSpan(request);
    try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
      MDC.put("traceId", span.context().traceId());
      MDC.put("traceparent", traceParent(span));
      try {
        checkServerLimits(request);
        String method = request.getMethod();
        String path = request.getRequestURI().substring(request.getContextPath().length());
        Route route = operations.path(path);
        if (!KNOWN_METHODS.contains(method) || "TRACE".equals(method)) {
          throw Problems.methodNotAllowed(route == null ? null : allow(route));
        }
        if (route != null && route.operations().get(method) == null) {
          throw Problems.methodNotAllowed(allow(route));
        }
        Match match = operations.match(method, path);
        RequestContext context = null;
        if (match == null) {
          context = tokenService.authenticate(request.getHeader("Authorization"));
          MDC.put("userId", context.subject());
          throw Problems.unknownPath();
        }
        Operation operation = match.operation();
        operationId = operation.id();
        MDC.put("operationId", operationId);
        request.setAttribute("operationId", operationId);
        request.setAttribute("operationMatch", match);
        match.variables().forEach((name, value) -> MDC.put(name, value));
        String vocabularyName =
            match.variables().getOrDefault("vocabularyName", match.variables().get("name"));
        if (vocabularyName != null) {
          MDC.put("vocabularyName", vocabularyName);
        }
        if (!operation.publicAccess()) {
          context = tokenService.authenticate(request.getHeader("Authorization"));
          MDC.put("userId", context.subject());
          request.setAttribute("requestContext", context);
          if (operation.admin() ? !context.admin() : !context.viewer()) {
            throw Problems.forbidden();
          }
        }
        checkAccept(request, operation.responseKind());
        checkContent(request, match);
        if (match.route().upload() && "POST".equals(method)) {
          upload = uploadSlots.tryAcquire();
          if (!upload) {
            throw Problems.uploadsUnavailable();
          }
        }
        wrapped.setAccept(
            operation.responseKind() == ResponseKind.TURTLE
                ? "text/turtle, application/problem+json"
                : "application/json, application/problem+json");
        filterChain.doFilter(wrapped, response);
        if (response.getStatus() >= 200
            && response.getStatus() < 400
            && response.getStatus() != 204) {
          if (operation.responseKind() == ResponseKind.TURTLE) {
            response.setContentType("text/turtle");
          } else if (operation.responseKind() == ResponseKind.JSON) {
            response.setContentType("application/json");
          }
        }
      } catch (Problems.ProblemException exception) {
        if (!response.isCommitted()) {
          writeProblem(response, exception);
        }
      } finally {
        if (upload) {
          uploadSlots.release();
        }
      }
    } finally {
      span.end();
      int status = response.getStatus();
      Counter.builder("vocabulary.requests")
          .tag("operation", operationId)
          .register(meterRegistry)
          .increment();
      Timer.builder("vocabulary.duration")
          .tag("operation", operationId)
          .register(meterRegistry)
          .record(System.nanoTime() - started, TimeUnit.NANOSECONDS);
      if (status >= 400) {
        Counter.builder("vocabulary.errors")
            .tag("operation", operationId)
            .tag("status", Integer.toString(status))
            .register(meterRegistry)
            .increment();
      }
      MDC.put("traceId", "none");
      MDC.put("correlationId", "none");
      MDC.put("operationId", "none");
      MDC.remove("userId");
      MDC.remove("vocabularyName");
      MDC.remove("version");
      MDC.remove("name");
      MDC.remove("traceparent");
    }
  }

  private static void checkServerLimits(HttpServletRequest request) {
    String query = request.getQueryString();
    long requestLine =
        request.getMethod().length()
            + request.getRequestURI().length()
            + (query == null ? 0 : query.length() + 1)
            + 16;
    if (requestLine > 8192) {
      throw Problems.uriTooLong();
    }
    long headerSize = 2;
    for (String name : java.util.Collections.list(request.getHeaderNames())) {
      for (String value : java.util.Collections.list(request.getHeaders(name))) {
        headerSize += name.length() + value.length() + 4;
      }
    }
    if (headerSize > 8192) {
      throw Problems.headersTooLarge();
    }
  }

  private Span startSpan(HttpServletRequest request) {
    Span.Builder builder = tracer.spanBuilder().name("vocabulary-request");
    String incoming = request.getHeader("traceparent");
    Matcher matcher = incoming == null ? null : TRACE_PARENT.matcher(incoming);
    if (matcher != null && matcher.matches()) {
      String traceId = matcher.group(1);
      String parentId = matcher.group(2);
      if (!traceId.equals("00000000000000000000000000000000")
          && !parentId.equals("0000000000000000")) {
        builder.setParent(
            tracer
                .traceContextBuilder()
                .traceId(traceId)
                .spanId(parentId)
                .sampled((Integer.parseInt(matcher.group(3), 16) & 1) == 1)
                .build());
      }
    }
    return builder.start();
  }

  private static String correlationId(HttpServletRequest request) {
    String value = request.getHeader("X-Correlation-Id");
    return value == null || value.isBlank() ? UUID.randomUUID().toString() : value;
  }

  private static String traceParent(Span span) {
    String sampled = Boolean.FALSE.equals(span.context().sampled()) ? "00" : "01";
    return "00-" + span.context().traceId() + "-" + span.context().spanId() + "-" + sampled;
  }

  private static String allow(Route route) {
    return String.join(", ", route.operations().keySet());
  }

  private static void checkAccept(HttpServletRequest request, ResponseKind kind) {
    String accept = request.getHeader("Accept");
    if (accept == null || accept.isBlank()) {
      return;
    }
    try {
      List<MediaType> types = MediaType.parseMediaTypes(accept);
      boolean accepted =
          types.stream()
              .anyMatch(
                  type -> {
                    if (type.getQualityValue() <= 0) {
                      return false;
                    }
                    if (type.isWildcardType()) {
                      return true;
                    }
                    if (type.isWildcardSubtype()) {
                      return type.getType().equals("application");
                    }
                    if (kind == ResponseKind.TURTLE) {
                      return type.getType().equals("text") && type.getSubtype().equals("turtle");
                    }
                    if (kind == ResponseKind.YAML) {
                      return (type.getType().equals("text") && type.getSubtype().equals("yaml"))
                          || (type.getType().equals("application")
                              && type.getSubtype().equals("yaml"));
                    }
                    return type.getType().equals("application")
                        && (type.getSubtype().equals("json")
                            || type.getSubtype().equals("problem+json")
                            || type.getSubtype().equals("*"));
                  });
      if (!accepted) {
        throw Problems.notAcceptable();
      }
    } catch (Problems.ProblemException exception) {
      throw exception;
    } catch (Exception exception) {
      throw Problems.notAcceptable();
    }
  }

  private static void checkContent(HttpServletRequest request, Match match) {
    String method = request.getMethod();
    if (!("POST".equals(method) || "PATCH".equals(method))) {
      return;
    }
    String contentType = request.getContentType();
    if (match.route().multipart()) {
      if (!RequestValidation.multipartMediaType(contentType)) {
        throw Problems.unsupportedMediaType();
      }
      if (request.getContentLengthLong() > RequestValidation.MAX_MULTIPART_SIZE) {
        throw Problems.multipartTooLarge();
      }
    } else if (match.route().jsonBody()) {
      if (!RequestValidation.jsonMediaType(contentType)) {
        throw Problems.unsupportedMediaType();
      }
      if (request.getContentLengthLong() > RequestValidation.MAX_JSON_SIZE) {
        throw Problems.tooLarge(false);
      }
    }
  }

  private void writeProblem(HttpServletResponse response, Problems.ProblemException exception)
      throws IOException {
    response.resetBuffer();
    response.setStatus(exception.problem().status());
    response.setContentType("application/problem+json");
    if (exception.retryAfter() != null) {
      if (exception.problem().status() == 405) {
        if (exception.retryAfter() != null && !exception.retryAfter().isEmpty()) {
          response.setHeader("Allow", exception.retryAfter());
        }
      } else {
        response.setHeader("Retry-After", exception.retryAfter());
      }
    }
    objectMapper.writeValue(response.getOutputStream(), exception.problem());
  }
}
