package be.simpl.vocabulary;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

@Component
public class Pagination {
  public record Links(String self, String first, String prev, String next, String last) {}

  public Links links(
      String path,
      Map<String, List<String>> parameters,
      List<String> parameterOrder,
      int page,
      int pageSize,
      long total) {
    int totalPages = total == 0 ? 0 : (int) ((total + pageSize - 1) / pageSize);
    String self = link(path, parameters, parameterOrder, page, pageSize);
    String first = link(path, parameters, parameterOrder, 1, pageSize);
    String prev = null;
    if (total > 0 && page > 1) {
      prev = link(path, parameters, parameterOrder, Math.min(page - 1, totalPages), pageSize);
    }
    String next =
        page < totalPages ? link(path, parameters, parameterOrder, page + 1, pageSize) : null;
    String last = total > 0 ? link(path, parameters, parameterOrder, totalPages, pageSize) : null;
    return new Links(self, first, prev, next, last);
  }

  private static String link(
      String path,
      Map<String, List<String>> parameters,
      List<String> parameterOrder,
      int page,
      int pageSize) {
    StringBuilder result = new StringBuilder(path);
    result.append("?page=").append(page).append("&pageSize=").append(pageSize);
    for (String name : parameterOrder) {
      if (name.equals("page") || name.equals("pageSize")) {
        continue;
      }
      List<String> values = parameters.get(name);
      if (values != null) {
        for (String value : values) {
          result
              .append('&')
              .append(UriUtils.encodeQueryParam(name, java.nio.charset.StandardCharsets.UTF_8))
              .append('=')
              .append(UriUtils.encodeQueryParam(value, java.nio.charset.StandardCharsets.UTF_8));
        }
      }
    }
    return result.toString();
  }

  public static <T> Model.Page<T> page(
      String path,
      Map<String, List<String>> parameters,
      List<String> parameterOrder,
      int page,
      int pageSize,
      long total,
      List<T> items,
      Pagination pagination) {
    Links links = pagination.links(path, parameters, parameterOrder, page, pageSize, total);
    int totalPages = total == 0 ? 0 : (int) ((total + pageSize - 1) / pageSize);
    return new Model.Page<>(
        page,
        totalPages,
        total,
        pageSize,
        links.self(),
        links.first(),
        links.prev(),
        links.next(),
        links.last(),
        items);
  }
}
