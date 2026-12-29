package eu.simpl.vocabulary.security;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabulary.security.OperationTable.Access;
import eu.simpl.vocabulary.security.OperationTable.Kind;
import eu.simpl.vocabulary.security.OperationTable.Match;
import eu.simpl.vocabulary.security.OperationTable.Operation;
import eu.simpl.vocabulary.security.OperationTable.PathEntry;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OperationTableTest {

    @Test
    void matchesFixedPath() {
        Match match = OperationTable.match("/v1/health");
        assertThat(match).isNotNull();
        assertThat(match.entry().fixed()).isTrue();
        assertThat(match.entry().path()).isEqualTo("/v1/health");
        assertThat(match.name()).isNull();
        assertThat(match.version()).isNull();
        Operation get = match.operation("GET");
        assertThat(get.id()).isEqualTo("getHealth");
        assertThat(get.access()).isEqualTo(Access.PUBLIC);
        assertThat(get.kind()).isEqualTo(Kind.JSON);
        assertThat(get.multipart()).isFalse();
        assertThat(get.jsonBody()).isFalse();
        assertThat(match.operation("POST")).isNull();
    }

    @Test
    void fixedPathWinsOverParameterPattern() {
        // "searches" would fit the /v1/vocabularies/{vocabularyName} pattern, but the fixed entry wins
        Match searches = OperationTable.match("/v1/vocabularies/searches");
        assertThat(searches.entry().fixed()).isTrue();
        assertThat(searches.entry().path()).isEqualTo("/v1/vocabularies/searches");
        assertThat(searches.name()).isNull();
        assertThat(searches.operation("POST").id()).isEqualTo("searchVocabularies");
        assertThat(searches.operation("POST").jsonBody()).isTrue();
        assertThat(searches.operation("GET")).isNull();

        // same for the external content endpoint against /v1/external-vocabularies/{name}
        Match content = OperationTable.match("/v1/external-vocabularies/content");
        assertThat(content.entry().fixed()).isTrue();
        assertThat(content.name()).isNull();
        assertThat(content.operation("POST").id()).isEqualTo("downloadExternalVocabularyContent");
        assertThat(content.operation("POST").kind()).isEqualTo(Kind.DOWNLOAD);

        // the singular external search path of the OpenAPI document
        Match externalSearches = OperationTable.match("/v1/external-vocabulary/searches");
        assertThat(externalSearches.entry().fixed()).isTrue();
        assertThat(externalSearches.operation("POST").id()).isEqualTo("searchExternalVocabularies");
    }

    @Test
    void matchesNameParameter() {
        Match match = OperationTable.match("/v1/vocabularies/Foo");
        assertThat(match).isNotNull();
        assertThat(match.entry().fixed()).isFalse();
        assertThat(match.name()).isEqualTo("Foo");
        assertThat(match.version()).isNull();
        assertThat(match.operation("GET").id()).isEqualTo("getVocabulary");
        assertThat(match.operation("GET").access()).isEqualTo(Access.VIEWER);
        Operation patch = match.operation("PATCH");
        assertThat(patch.id()).isEqualTo("updateVocabularyStatus");
        assertThat(patch.access()).isEqualTo(Access.ADMIN);
        assertThat(patch.jsonBody()).isTrue();
        assertThat(match.operation("POST")).isNull();
        assertThat(match.operation("DELETE")).isNull();
    }

    @Test
    void matchesVersionsParameter() {
        Match match = OperationTable.match("/v1/vocabularies/Foo/versions");
        assertThat(match).isNotNull();
        assertThat(match.name()).isEqualTo("Foo");
        assertThat(match.version()).isNull();
        assertThat(match.operation("GET").id()).isEqualTo("getVocabularyVersions");
        Operation post = match.operation("POST");
        assertThat(post.id()).isEqualTo("createVocabularyVersion");
        assertThat(post.access()).isEqualTo(Access.ADMIN);
        assertThat(post.multipart()).isTrue();
    }

    @Test
    void matchesVersionParameter() {
        Match match = OperationTable.match("/v1/vocabularies/Foo/versions/2");
        assertThat(match).isNotNull();
        assertThat(match.name()).isEqualTo("Foo");
        assertThat(match.version()).isEqualTo("2");
        assertThat(match.operation("GET").id()).isEqualTo("getVocabularyVersion");
        assertThat(match.operation("PATCH").id()).isEqualTo("updateVocabularyVersionStatus");
        assertThat(match.operation("DELETE")).isNull();
    }

    @Test
    void matchesContentPaths() {
        Match latest = OperationTable.match("/v1/content/Foo");
        assertThat(latest.name()).isEqualTo("Foo");
        assertThat(latest.version()).isNull();
        assertThat(latest.operation("GET").id()).isEqualTo("downloadVocabulary");
        assertThat(latest.operation("GET").kind()).isEqualTo(Kind.DOWNLOAD);

        Match version = OperationTable.match("/v1/content/Foo/versions/7");
        assertThat(version.name()).isEqualTo("Foo");
        assertThat(version.version()).isEqualTo("7");
        assertThat(version.operation("GET").id()).isEqualTo("downloadVocabularyVersion");
    }

    @Test
    void matchesExternalPaths() {
        Match external = OperationTable.match("/v1/external-vocabularies/DublinCore");
        assertThat(external.name()).isEqualTo("DublinCore");
        assertThat(external.operation("GET").id()).isEqualTo("getExternalVocabulary");
        Operation delete = external.operation("DELETE");
        assertThat(delete.id()).isEqualTo("deleteExternalVocabulary");
        assertThat(delete.access()).isEqualTo(Access.ADMIN);
        assertThat(external.operation("PATCH")).isNull();

        Match content = OperationTable.match("/v1/external-vocabularies/DublinCore/content");
        assertThat(content.name()).isEqualTo("DublinCore");
        assertThat(content.operation("GET").id()).isEqualTo("getExternalVocabularyContentByName");
        assertThat(content.operation("GET").kind()).isEqualTo(Kind.DOWNLOAD);

        Match list = OperationTable.match("/v1/external-vocabularies");
        assertThat(list.entry().fixed()).isTrue();
        assertThat(list.operation("GET").id()).isEqualTo("getExternalVocabularies");
        assertThat(list.operation("POST").id()).isEqualTo("createExternalVocabulary");
        assertThat(list.operation("POST").multipart()).isTrue();
    }

    @Test
    void openApiDocumentIsPublicYaml() {
        Match match = OperationTable.match("/v1/openapi.yaml");
        assertThat(match).isNotNull();
        Operation get = match.operation("GET");
        assertThat(get.id()).isEqualTo("serveOpenApi");
        assertThat(get.access()).isEqualTo(Access.PUBLIC);
        assertThat(get.kind()).isEqualTo(Kind.YAML);
    }

    @Test
    void unknownPathsDoNotMatch() {
        assertThat(OperationTable.match("/v1/unknown")).isNull();
        assertThat(OperationTable.match("/v1/vocabularies/")).isNull();
        assertThat(OperationTable.match("/v1/vocabularies/Foo/extra")).isNull();
        assertThat(OperationTable.match("/v1/vocabularies/Foo/versions/2/extra")).isNull();
        assertThat(OperationTable.match("/v1/content/")).isNull();
        assertThat(OperationTable.match("")).isNull();
        assertThat(OperationTable.match("/")).isNull();
    }

    @Test
    void allowListsTheDeclaredMethodsInOrder() {
        assertThat(OperationTable.match("/v1/vocabularies").entry().allow()).isEqualTo("GET, POST");
        assertThat(OperationTable.match("/v1/vocabularies/Foo").entry().allow()).isEqualTo("GET, PATCH");
        assertThat(OperationTable.match("/v1/health").entry().allow()).isEqualTo("GET");
        assertThat(OperationTable.match("/v1/external-vocabularies/Foo").entry().allow())
                .isEqualTo("GET, DELETE");
    }

    @Test
    void operationIdsCoverEveryDeclaredOperation() {
        Set<String> ids = OperationTable.operationIds();
        assertThat(ids).hasSize(20);
        assertThat(ids).containsAll(List.of(
                "getHealth", "serveOpenApi", "getVocabularies", "createVocabulary", "searchVocabularies",
                "getVocabulary", "updateVocabularyStatus", "getVocabularyVersions", "createVocabularyVersion",
                "getVocabularyVersion", "updateVocabularyVersionStatus", "downloadVocabulary",
                "downloadVocabularyVersion", "getExternalVocabularies", "createExternalVocabulary",
                "searchExternalVocabularies", "downloadExternalVocabularyContent", "getExternalVocabulary",
                "deleteExternalVocabulary", "getExternalVocabularyContentByName"));
    }

    @Test
    void entriesAreCompleteAndConsistent() {
        List<PathEntry> entries = OperationTable.entries();
        assertThat(entries).hasSize(14);
        for (PathEntry entry : entries) {
            assertThat(entry.byMethod()).isNotEmpty();
            if (entry.fixed()) {
                assertThat(entry.pattern()).isNull();
                assertThat(entry.path()).startsWith("/v1/");
            } else {
                assertThat(entry.pattern()).isNotNull();
            }
            for (Operation operation : entry.byMethod().values()) {
                assertThat(operation.id()).isNotBlank();
                assertThat(operation.access()).isNotNull();
                assertThat(operation.kind()).isNotNull();
            }
        }
    }
}
