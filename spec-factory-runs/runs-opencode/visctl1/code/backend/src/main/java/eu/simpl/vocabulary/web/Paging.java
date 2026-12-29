package eu.simpl.vocabulary.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Paging links (D22, D59, D78, D110, D111): page and pageSize first, then the request parameters
 *  in request order; self and first always, prev, next and last when they exist. */
public final class Paging {

    private Paging() {
    }

    public record Links(String self, String first, String prev, String next, String last) {
    }

    public static Links links(String basePath, LinkedHashMap<String, String> params, int page, int pageSize,
                              long total) {
        long totalPages = total == 0 ? 0 : (total + pageSize - 1) / pageSize;
        String self = link(basePath, params, page, pageSize);
        String first = link(basePath, params, 1, pageSize);
        String prev = null;
        String next = null;
        String last = null;
        if (total > 0) {
            last = link(basePath, params, (int) totalPages, pageSize);
            if (page > 1) {
                // D59: on a page beyond the last page the prev link points to the last page.
                prev = link(basePath, params, (int) Math.min(page - 1L, totalPages), pageSize);
            }
            if (page < totalPages) {
                next = link(basePath, params, page + 1, pageSize);
            }
        }
        return new Links(self, first, prev, next, last);
    }

    private static String link(String basePath, Map<String, String> params, int page, int pageSize) {
        StringBuilder sb = new StringBuilder(basePath).append("?page=").append(page).append("&pageSize=")
                .append(pageSize);
        for (Map.Entry<String, String> entry : params.entrySet()) {
            sb.append('&').append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }
        return sb.toString();
    }

    static String encode(String value) {
        // D168: a space is %20, a plus sign stays a plus sign.
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
