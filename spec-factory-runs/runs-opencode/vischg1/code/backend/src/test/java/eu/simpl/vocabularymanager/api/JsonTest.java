package eu.simpl.vocabularymanager.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.simpl.vocabularymanager.domain.ValidationResult;
import eu.simpl.vocabularymanager.domain.VocabularyService.SearchItem;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {

    private static final String BASE = "https://authority.example/vocabulary-manager";

    private static VocabularyRow vocabRow() {
        return new VocabularyRow(
                "Alpha", "ACTIVE", "tester", "2025-01-01T00:00:00Z", "2025-01-02T00:00:00Z", 2, "desc");
    }

    private static VersionRow versionRow() {
        return new VersionRow(
                "Alpha",
                1,
                "DEPRECATED",
                "desc",
                "chlog",
                "tester",
                "2025-01-01T00:00:00Z",
                "2025-01-02T00:00:00Z",
                "hash");
    }

    @Test
    void vocabularyShape() {
        Map<String, Object> json = Json.vocabulary(vocabRow(), BASE);
        assertEquals("/vocabularies/Alpha", json.get("href"));
        assertEquals(BASE + "/content/Alpha", json.get("contentHref"));
        assertEquals("Alpha", json.get("name"));
        assertEquals(2, json.get("version"));
        assertEquals("desc", json.get("description"));
        assertEquals("ACTIVE", json.get("status"));
        assertEquals("tester", json.get("createdBy"));
        assertEquals("2025-01-01T00:00:00Z", json.get("creationDate"));
        assertEquals("2025-01-02T00:00:00Z", json.get("lastUpdateDate"));
    }

    @Test
    void versionShape() {
        Map<String, Object> json = Json.version(versionRow(), BASE, 2);
        assertEquals("/vocabularies/Alpha/versions/1", json.get("href"));
        assertEquals(BASE + "/content/Alpha/versions/1", json.get("contentHref"));
        assertEquals("/vocabularies/Alpha/versions/2", json.get("latestVersionHref"));
        assertEquals("chlog", json.get("changelog"));
        assertEquals(1, json.get("version"));
    }

    @Test
    void createdVersionAlwaysCarriesWarnings() {
        Map<String, Object> without = Json.createdVersion(versionRow(), BASE, 2, List.of());
        assertTrue(without.containsKey("validationWarnings"));
        assertEquals(List.of(), without.get("validationWarnings"));

        ValidationResult.Warning warning = new ValidationResult.Warning("code", "description", "location", 0);
        Map<String, Object> with = Json.createdVersion(versionRow(), BASE, 2, List.of(warning));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> warnings = (List<Map<String, Object>>) with.get("validationWarnings");
        assertEquals(1, warnings.size());
        assertEquals("code", warnings.get(0).get("code"));
        assertEquals("description", warnings.get(0).get("description"));
        assertEquals("location", warnings.get(0).get("location"));
    }

    @Test
    void externalShapeOmitsAbsentOptionals() {
        ExternalRow full = new ExternalRow(
                "urn:vm:external:Ext",
                "Ext",
                "http://example.com/ns#",
                List.of("http://alias.example/a"),
                "http://source.example/s",
                "description",
                "tester",
                "2025-01-01T00:00:00Z");
        Map<String, Object> json = Json.external(full);
        assertEquals("/external-vocabularies/Ext", json.get("href"));
        assertEquals("http://example.com/ns#", json.get("namespaceUri"));
        assertEquals(List.of("http://alias.example/a"), json.get("aliasUris"));
        assertEquals("http://source.example/s", json.get("sourceUri"));
        assertEquals("description", json.get("description"));

        ExternalRow minimal = new ExternalRow(
                "urn:vm:external:Ext",
                "Ext",
                "http://example.com/ns#",
                List.of(),
                null,
                null,
                "tester",
                "2025-01-01T00:00:00Z");
        Map<String, Object> minimalJson = Json.external(minimal);
        assertFalse(minimalJson.containsKey("sourceUri"));
        assertFalse(minimalJson.containsKey("description"));
        assertTrue(minimalJson.containsKey("aliasUris"));
    }

    @Test
    void searchItemShape() {
        SearchItem item = new SearchItem(
                "/vocabularies/Alpha/versions/2", BASE + "/content/Alpha/versions/2", "Alpha", 2, "ACTIVE", true);
        Map<String, Object> json = Json.searchItem(item);
        assertEquals("/vocabularies/Alpha/versions/2", json.get("href"));
        assertEquals("Alpha", json.get("name"));
        assertEquals(2, json.get("version"));
        assertEquals("ACTIVE", json.get("status"));
        assertEquals(true, json.get("latest"));
    }

    @Test
    void pageShapeMergesLinks() {
        Map<String, Object> page = Json.page(1, 20, 45, Map.of("self", "/vocabularies?page=1&pageSize=20"), List.of());
        assertEquals(1, page.get("page"));
        assertEquals(3L, page.get("totalPages"));
        assertEquals(45L, page.get("total"));
        assertEquals(20, page.get("pageSize"));
        assertEquals("/vocabularies?page=1&pageSize=20", page.get("self"));
        assertTrue(page.containsKey("items"));

        Map<String, Object> noLinks = Json.page(1, 20, 0, null, List.of());
        assertFalse(noLinks.containsKey("self"));
        assertEquals(0L, noLinks.get("totalPages"));
    }

    @Test
    void searchPageShape() {
        Map<String, Object> empty = Json.searchPage(List.of());
        assertEquals(1, empty.get("page"));
        assertEquals(100, empty.get("pageSize"));
        assertEquals(0, empty.get("total"));
        assertEquals(0, empty.get("totalPages"));

        Map<String, Object> one = Json.searchPage(List.of(Map.of("name", "Alpha")));
        assertEquals(1, one.get("total"));
        assertEquals(1, one.get("totalPages"));
    }
}
