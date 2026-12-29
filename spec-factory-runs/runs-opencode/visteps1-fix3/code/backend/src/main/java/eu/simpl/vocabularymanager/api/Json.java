package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.domain.ValidationResult;
import eu.simpl.vocabularymanager.domain.VocabularyService.SearchItem;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shapes the wire format of the OpenAPI, with the changes the decisions make (D5, D10, D27). */
public final class Json {

    private Json() {}

    public static Map<String, Object> vocabulary(VocabularyRow row, String contentBase) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("href", "/vocabularies/" + row.name());
        m.put("contentHref", contentBase + "/content/" + row.name());
        m.put("name", row.name());
        m.put("version", row.latestVersion());
        m.put("description", row.latestDescription());
        m.put("status", row.status());
        m.put("createdBy", row.createdBy());
        m.put("creationDate", row.creationDate());
        m.put("lastUpdateDate", row.lastUpdateDate());
        return m;
    }

    public static Map<String, Object> version(VersionRow row, String contentBase, int latestVersion) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("href", "/vocabularies/" + row.name() + "/versions/" + row.version());
        m.put("contentHref", contentBase + "/content/" + row.name() + "/versions/" + row.version());
        m.put("latestVersionHref", "/vocabularies/" + row.name() + "/versions/" + latestVersion);
        m.put("name", row.name());
        m.put("version", row.version());
        m.put("description", row.description());
        m.put("changelog", row.changelog());
        m.put("status", row.status());
        m.put("createdBy", row.createdBy());
        m.put("creationDate", row.creationDate());
        m.put("lastUpdateDate", row.lastUpdateDate());
        return m;
    }

    public static Map<String, Object> createdVersion(
            VersionRow row, String contentBase, int latestVersion, List<ValidationResult.Warning> warnings) {
        Map<String, Object> m = version(row, contentBase, latestVersion);
        List<Map<String, Object>> list = new ArrayList<>();
        for (ValidationResult.Warning warning : warnings) {
            Map<String, Object> w = new LinkedHashMap<>();
            w.put("code", warning.code());
            w.put("description", warning.description());
            w.put("location", warning.location());
            list.add(w);
        }
        m.put("validationWarnings", list); // always present (D10)
        return m;
    }

    public static Map<String, Object> external(ExternalRow row) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("href", "/external-vocabularies/" + row.name());
        m.put("name", row.name());
        m.put("namespaceUri", row.namespaceUri());
        m.put("aliasUris", row.aliasUris()); // always present (D110)
        if (row.sourceUri() != null) {
            m.put("sourceUri", row.sourceUri());
        }
        if (row.description() != null) {
            m.put("description", row.description());
        }
        m.put("createdBy", row.createdBy());
        m.put("creationDate", row.creationDate());
        return m;
    }

    public static Map<String, Object> searchItem(SearchItem item) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("href", item.href());
        m.put("contentHref", item.contentHref());
        m.put("name", item.name());
        m.put("version", item.version());
        m.put("status", item.status());
        m.put("latest", item.latest());
        return m;
    }

    /** A paged list answer: page fields, links, then items (D22, D38, D153). */
    public static Map<String, Object> page(
            int page, int pageSize, long total, Map<String, String> links, List<Map<String, Object>> items) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("page", page);
        m.put("totalPages", ApiSupport.totalPages(total, pageSize));
        m.put("total", total);
        m.put("pageSize", pageSize);
        if (links != null) {
            m.putAll(links);
        }
        m.put("items", items);
        return m;
    }

    /** A search answer: items, then the fixed paging fields, no links (D38, D153). */
    public static Map<String, Object> searchPage(List<Map<String, Object>> items) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("items", items);
        m.put("page", 1);
        m.put("pageSize", 100);
        m.put("total", items.size());
        m.put("totalPages", items.isEmpty() ? 0 : 1);
        return m;
    }
}
