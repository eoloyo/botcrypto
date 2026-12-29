package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The wire records of Dto: null fields of the NON_NULL records stay out of the JSON (D25, D26,
 * D31) and the wire names are the record component names.
 */
class DtoTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void pageResponseOmitsNullLinks() throws Exception {
        Dto.PageResponse<String> page = new Dto.PageResponse<>(1, 0, 0L, 20,
                "/vocabularies?page=1&pageSize=20", "/vocabularies?page=1&pageSize=20",
                null, null, null, List.of());
        JsonNode node = mapper.readTree(mapper.writeValueAsString(page));
        assertThat(node.get("page").asInt()).isEqualTo(1);
        assertThat(node.get("totalPages").asInt()).isEqualTo(0);
        assertThat(node.get("total").asLong()).isEqualTo(0L);
        assertThat(node.get("pageSize").asInt()).isEqualTo(20);
        assertThat(node.get("self").asText()).isEqualTo("/vocabularies?page=1&pageSize=20");
        assertThat(node.has("prev")).isFalse();
        assertThat(node.has("next")).isFalse();
        assertThat(node.has("last")).isFalse();
        assertThat(node.get("items").isArray()).isTrue();
    }

    @Test
    void pageResponseKeepsNonNullLinks() throws Exception {
        Dto.PageResponse<String> page = new Dto.PageResponse<>(2, 3, 25L, 10,
                "self", "first", "prev", "next", "last", List.of("a"));
        JsonNode node = mapper.readTree(mapper.writeValueAsString(page));
        assertThat(node.get("prev").asText()).isEqualTo("prev");
        assertThat(node.get("next").asText()).isEqualTo("next");
        assertThat(node.get("last").asText()).isEqualTo("last");
        assertThat(node.get("items").get(0).asText()).isEqualTo("a");
    }

    @Test
    void externalVocabularyResponseOmitsNullFields() throws Exception {
        Dto.ExternalVocabularyResponse response = new Dto.ExternalVocabularyResponse(
                "/external-vocabularies/Abc", "Abc", "https://example.com/ns", null,
                null, null, "user", "2024-03-01T10:15:30Z");
        JsonNode node = mapper.readTree(mapper.writeValueAsString(response));
        assertThat(node.get("href").asText()).isEqualTo("/external-vocabularies/Abc");
        assertThat(node.get("namespaceUri").asText()).isEqualTo("https://example.com/ns");
        assertThat(node.has("aliasUris")).isFalse();
        assertThat(node.has("sourceUri")).isFalse();
        assertThat(node.has("description")).isFalse();
        assertThat(node.get("createdBy").asText()).isEqualTo("user");
        assertThat(node.get("creationDate").asText()).isEqualTo("2024-03-01T10:15:30Z");
    }

    @Test
    void vocabularyResponseUsesWireNames() throws Exception {
        Dto.VocabularyResponse response = new Dto.VocabularyResponse("/vocabularies/Abc",
                "https://base/content/Abc", "Abc", 2, "desc", "ACTIVE", "user",
                "2024-03-01T10:15:30Z", "2024-03-02T10:15:30Z");
        JsonNode node = mapper.readTree(mapper.writeValueAsString(response));
        assertThat(node.get("href").asText()).isEqualTo("/vocabularies/Abc");
        assertThat(node.get("contentHref").asText()).isEqualTo("https://base/content/Abc");
        assertThat(node.get("version").asInt()).isEqualTo(2);
        assertThat(node.get("lastUpdateDate").asText()).isEqualTo("2024-03-02T10:15:30Z");
    }

    @Test
    void versionCreatedResponseCarriesWarnings() throws Exception {
        Dto.VersionCreatedResponse response = new Dto.VersionCreatedResponse(
                "/vocabularies/Abc/versions/1", "https://base/content/Abc/versions/1",
                "/vocabularies/Abc/versions/1", "Abc", 1, "desc", "log", "ACTIVE", "user",
                "2024-03-01T10:15:30Z", "2024-03-01T10:15:30Z",
                List.of(new Dto.WarningResponse("CODE", "description", "line 1")));
        JsonNode node = mapper.readTree(mapper.writeValueAsString(response));
        assertThat(node.get("changelog").asText()).isEqualTo("log");
        assertThat(node.get("latestVersionHref").asText()).isEqualTo("/vocabularies/Abc/versions/1");
        JsonNode warnings = node.get("validationWarnings");
        assertThat(warnings.isArray()).isTrue();
        assertThat(warnings.get(0).get("code").asText()).isEqualTo("CODE");
        assertThat(warnings.get(0).get("location").asText()).isEqualTo("line 1");
    }

    @Test
    void searchItemResponseHasLatestFlag() throws Exception {
        Dto.SearchItemResponse response = new Dto.SearchItemResponse("/vocabularies/Abc/versions/1",
                "https://base/content/Abc/versions/1", "Abc", 1, "ACTIVE", true);
        JsonNode node = mapper.readTree(mapper.writeValueAsString(response));
        assertThat(node.get("latest").asBoolean()).isTrue();
        assertThat(node.get("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    void healthResponseWireName() throws Exception {
        JsonNode node = mapper.readTree(mapper.writeValueAsString(new Dto.HealthResponse("UP")));
        assertThat(node.get("status").asText()).isEqualTo("UP");
        assertThat(node.size()).isEqualTo(1);
    }
}
