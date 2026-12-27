package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class RequestSupport {
    public static final Pattern NAME_PATTERN = Pattern.compile("^[A-Z][a-zA-Z0-9]*$");
    public static final Pattern FILTER_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9]+$");
    public static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}(T.*)?$");

    private final VocabularyManagerProperties properties;

    public RequestSupport(VocabularyManagerProperties properties) {
        this.properties = properties;
    }

    public String validateNamePath(String value, String parameter) {
        if (value == null
                || value.length() < 3
                || value.length() > 64
                || !NAME_PATTERN.matcher(value).matches()) {
            throw ProblemException.inputValidation(List.of(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "Path parameter '" + parameter + "' is not valid.",
                    "path",
                    parameter,
                    null)));
        }
        return value;
    }

    public int validateVersionPath(String value, String parameter) {
        Integer parsed = parsePositiveInt32(value);
        if (parsed == null) {
            throw ProblemException.inputValidation(List.of(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "Path parameter '" + parameter + "' is not valid.",
                    "path",
                    parameter,
                    null)));
        }
        return parsed;
    }

    public Integer parsePositiveInt32(String value) {
        if (value == null || value.isEmpty() || !value.matches("[0-9]+")) return null;
        try {
            java.math.BigInteger number = new java.math.BigInteger(value);
            if (number.compareTo(java.math.BigInteger.ONE) < 0
                    || number.compareTo(java.math.BigInteger.valueOf(Integer.MAX_VALUE)) > 0) {
                return null;
            }
            return number.intValue();
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public String validateNameFilter(String value) {
        if (value == null
                || value.length() < 1
                || value.length() > 64
                || !FILTER_NAME_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("invalid name");
        }
        return value;
    }

    public String validateStatusFilter(String value) {
        if (!"ACTIVE".equals(value) && !"DEPRECATED".equals(value)) {
            throw new IllegalArgumentException("invalid status");
        }
        return value;
    }

    public String validateSort(String value, boolean forVersions) {
        List<String> allowed = forVersions
                ? List.of("name", "-name", "status", "-status", "creationDate", "-creationDate")
                : List.of(
                        "name",
                        "-name",
                        "status",
                        "-status",
                        "creationDate",
                        "-creationDate",
                        "lastUpdated",
                        "-lastUpdated");
        if (!allowed.contains(value)) throw new IllegalArgumentException("invalid sort");
        return value;
    }

    public int validatePage(String value) {
        Integer parsed = parsePositiveInt32(value);
        if (parsed == null) throw new IllegalArgumentException("invalid page");
        return parsed;
    }

    public int validatePageSize(String value) {
        Integer parsed = parsePositiveInt32(value);
        if (parsed == null || parsed > 100) throw new IllegalArgumentException("invalid page size");
        return parsed;
    }

    public DateFilter parseDateFilter(String value) {
        if (value == null || !DATE_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("invalid date");
        }
        if (value.length() == 10) {
            try {
                LocalDate date = LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
                return new DateFilter(null, date + "T00:00:00Z", date + "T23:59:59Z");
            } catch (DateTimeParseException exception) {
                throw new IllegalArgumentException("invalid date", exception);
            }
        }
        String datePart = value.substring(0, 10);
        try {
            LocalDate.parse(datePart, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("invalid date", exception);
        }
        try {
            OffsetDateTime offsetDateTime = OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            Instant instant = offsetDateTime.toInstant().truncatedTo(ChronoUnit.SECONDS);
            return new DateFilter(instant.toString(), null, null);
        } catch (DateTimeParseException ignored) {
            try {
                LocalDateTime local = LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                Instant instant = local.toInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
                return new DateFilter(instant.toString(), null, null);
            } catch (DateTimeParseException exception) {
                throw new IllegalArgumentException("invalid date", exception);
            }
        }
    }

    public boolean isAbsoluteUri(String value) {
        if (value == null || value.isEmpty()) return false;
        try {
            URI uri = new URI(value);
            return uri.isAbsolute()
                    && uri.getScheme() != null
                    && !uri.getScheme().isBlank();
        } catch (Exception exception) {
            return false;
        }
    }

    public String contentHref(String name, Integer version) {
        if (version == null) {
            return properties.contentBaseUrl() + "/content/" + name;
        }
        return properties.contentBaseUrl() + "/content/" + name + "/versions/" + version;
    }

    public String vocabularyHref(String name) {
        return "/vocabularies/" + name;
    }

    public String versionHref(String name, int version) {
        return "/vocabularies/" + name + "/versions/" + version;
    }

    public String externalHref(String name) {
        return "/external-vocabularies/" + name;
    }

    public <T> Map<String, Object> pagingLinks(
            String path, QuerySupport.ParsedQuery query, PageResult<T> page, int requestedPage, int pageSize) {
        int totalPages = page.totalPages();
        List<String> otherPairs = new ArrayList<>();
        for (QuerySupport.QueryPair pair : query.pairs()) {
            if ("page".equals(pair.key()) || "pageSize".equals(pair.key())) continue;
            otherPairs.add(pair.rawKey() + "=" + pair.rawValue());
        }
        Map<String, Object> links = new java.util.LinkedHashMap<>();
        links.put("self", link(path, requestedPage, pageSize, otherPairs));
        links.put("first", link(path, 1, pageSize, otherPairs));
        if (totalPages > 0) {
            if (requestedPage > 1) {
                int prevPage = Math.min(requestedPage - 1, totalPages);
                links.put("prev", link(path, prevPage, pageSize, otherPairs));
            }
            if (requestedPage < totalPages) {
                links.put("next", link(path, requestedPage + 1, pageSize, otherPairs));
            }
            links.put("last", link(path, totalPages, pageSize, otherPairs));
        }
        return links;
    }

    private String link(String path, int page, int pageSize, List<String> otherPairs) {
        StringBuilder builder = new StringBuilder(path);
        builder.append("?page=").append(page).append("&pageSize=").append(pageSize);
        for (String pair : otherPairs) {
            builder.append('&').append(pair);
        }
        return builder.toString();
    }

    public record DateFilter(String exact, String start, String end) {}
}
