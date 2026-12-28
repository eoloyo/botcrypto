package eu.simpl.vocabularymanager.api;

import java.util.ArrayList;
import java.util.List;

public final class Pagination {
  private Pagination() {}

  public record PageQuery(int page, int pageSize) {}

  public static PageQuery parse(QueryParams query) {
    String pageRaw = query.single("page");
    String sizeRaw = query.single("pageSize");
    int page = 1;
    int pageSize = 20;
    List<Dtos.Issue> issues = new ArrayList<>();
    if (pageRaw != null) {
      Integer parsed = parsePage(pageRaw, Integer.MAX_VALUE);
      if (parsed == null) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query", "page", "Query parameter 'page' must be an integer of at least 1."));
      } else {
        page = parsed;
      }
    }
    if (sizeRaw != null) {
      Integer parsed = parsePage(sizeRaw, 100);
      if (parsed == null) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query",
                "pageSize",
                "Query parameter 'pageSize' must be an integer between 1 and 100."));
      } else {
        pageSize = parsed;
      }
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    return new PageQuery(page, pageSize);
  }

  private static Integer parsePage(String value, int max) {
    if (!eu.simpl.vocabularymanager.validation.UriValidator.isDigits(value)) {
      return null;
    }
    try {
      long parsed = Long.parseLong(value);
      if (parsed < 1 || parsed > max || parsed > Integer.MAX_VALUE) {
        return null;
      }
      return (int) parsed;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  public static int totalPages(long total, int pageSize) {
    if (total <= 0) {
      return 0;
    }
    return (int) ((total + pageSize - 1) / pageSize);
  }

  public static String link(
      String path, int page, int pageSize, List<QueryParams.Entry> requestParams) {
    List<String> parts = new ArrayList<>();
    parts.add("page=" + page);
    parts.add("pageSize=" + pageSize);
    for (QueryParams.Entry entry : requestParams) {
      if ("page".equals(entry.name()) || "pageSize".equals(entry.name())) {
        continue;
      }
      parts.add(QueryParams.encode(entry.name()) + "=" + QueryParams.encode(entry.value()));
    }
    return path + "?" + String.join("&", parts);
  }

  public static <T> Dtos.PageResponse<T> page(
      String path,
      int page,
      int pageSize,
      long total,
      List<QueryParams.Entry> requestParams,
      List<T> items) {
    int totalPages = totalPages(total, pageSize);
    String self = link(path, page, pageSize, requestParams);
    String first = link(path, 1, pageSize, requestParams);
    String prev = null;
    if (total > 0 && page > 1) {
      int prevPage = page > totalPages ? totalPages : page - 1;
      prev = link(path, prevPage, pageSize, requestParams);
    }
    String next = null;
    if (total > 0 && page < totalPages) {
      next = link(path, page + 1, pageSize, requestParams);
    }
    String last = total > 0 ? link(path, totalPages, pageSize, requestParams) : null;
    return new Dtos.PageResponse<>(
        page, totalPages, total, pageSize, self, first, prev, next, last, items);
  }

  public static <T> Dtos.SearchResponse<T> searchResponse(List<T> items) {
    int total = items.size();
    return new Dtos.SearchResponse<>(1, total == 0 ? 0 : 1, (long) total, 100, items);
  }
}
