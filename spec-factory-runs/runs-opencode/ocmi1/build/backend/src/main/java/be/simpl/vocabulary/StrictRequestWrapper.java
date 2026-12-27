package be.simpl.vocabulary;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class StrictRequestWrapper extends HttpServletRequestWrapper {
  private final Map<String, List<String>> parameters;
  private final List<String> parameterOrder;
  private String accept;

  public StrictRequestWrapper(HttpServletRequest request) {
    super(request);
    this.parameters = new LinkedHashMap<>();
    this.parameterOrder = new ArrayList<>();
    String query = request.getQueryString();
    if (query != null && !query.isEmpty()) {
      for (String pair : query.split("&", -1)) {
        int equals = pair.indexOf('=');
        String rawName = equals < 0 ? pair : pair.substring(0, equals);
        String rawValue = equals < 0 ? "" : pair.substring(equals + 1);
        String name = decode(rawName);
        String value = decode(rawValue);
        if (!parameters.containsKey(name)) {
          parameterOrder.add(name);
        }
        parameters.computeIfAbsent(name, ignored -> new ArrayList<>()).add(value);
      }
    }
  }

  private static String decode(String value) {
    try {
      return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException exception) {
      return value;
    }
  }

  public void setAccept(String accept) {
    this.accept = accept;
  }

  @Override
  public String getHeader(String name) {
    return accept != null && "Accept".equalsIgnoreCase(name) ? accept : super.getHeader(name);
  }

  @Override
  public Enumeration<String> getHeaders(String name) {
    return accept != null && "Accept".equalsIgnoreCase(name)
        ? Collections.enumeration(List.of(accept))
        : super.getHeaders(name);
  }

  @Override
  public Enumeration<String> getHeaderNames() {
    List<String> names = Collections.list(super.getHeaderNames());
    if (accept != null && names.stream().noneMatch("Accept"::equalsIgnoreCase)) {
      names.add("Accept");
    }
    return Collections.enumeration(names);
  }

  @Override
  public String getParameter(String name) {
    List<String> values = parameters.get(name);
    return values == null || values.isEmpty() ? null : values.get(0);
  }

  @Override
  public Map<String, String[]> getParameterMap() {
    Map<String, String[]> result = new LinkedHashMap<>();
    parameters.forEach((name, values) -> result.put(name, values.toArray(String[]::new)));
    return Collections.unmodifiableMap(result);
  }

  @Override
  public Enumeration<String> getParameterNames() {
    return Collections.enumeration(parameters.keySet());
  }

  @Override
  public String[] getParameterValues(String name) {
    List<String> values = parameters.get(name);
    return values == null ? null : values.toArray(String[]::new);
  }

  public Map<String, List<String>> strictParameters() {
    return parameters;
  }

  public List<String> parameterOrder() {
    return parameterOrder;
  }
}
