package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class OperationsContractTest {
  private static Map<String, Object> contract;

  @BeforeAll
  static void loadContract() throws Exception {
    try (InputStream input =
        OperationsContractTest.class.getResourceAsStream("/openapi-decided.yaml")) {
      assertNotNull(input);
      contract = new Yaml().load(input);
    }
    Path docs = Path.of("..", "docs", "openapi-decided.yaml").toAbsolutePath().normalize();
    if (!Files.exists(docs)) {
      docs = Path.of("work", "docs", "openapi-decided.yaml").toAbsolutePath().normalize();
    }
    assertTrue(Files.exists(docs), docs.toString());
    Map<String, Object> published = new Yaml().load(Files.newInputStream(docs));
    assertEquals(contract, published);
  }

  @Test
  void routeTableMatchesEveryContractOperation() {
    Operations operations = new Operations();
    Map<String, Set<String>> expected = new HashMap<>();
    for (var pathEntry : paths().entrySet()) {
      String path = "/v1" + pathEntry.getKey();
      Map<String, Object> pathItem = map(pathEntry.getValue());
      Set<String> methods =
          pathItem.entrySet().stream()
              .filter(entry -> Set.of("get", "post", "patch", "delete").contains(entry.getKey()))
              .map(entry -> entry.getKey().toUpperCase())
              .collect(Collectors.toSet());
      expected.put(path, methods);
      for (var methodEntry : pathItem.entrySet()) {
        if (!Set.of("get", "post", "patch", "delete").contains(methodEntry.getKey())) {
          continue;
        }
        Map<String, Object> operation = map(methodEntry.getValue());
        Operations.Match match =
            operations.match(
                methodEntry.getKey().toUpperCase(),
                path.replace("{vocabularyName}", "Health")
                    .replace("{name}", "External")
                    .replace("{version}", "2"));
        assertNotNull(match, path + " " + methodEntry.getKey());
        assertEquals(operation.get("operationId"), match.operation().id());
        boolean admin = ((List<?>) operation.get("x-roles")).equals(List.of("GA_VOCABULARY_ADMIN"));
        assertEquals(admin, match.operation().admin(), match.operation().id());
        assertEquals(pathEntry.getKey().equals("/health"), match.operation().publicAccess());
        Map<String, Object> responses = map(operation.get("responses"));
        assertTrue(responses.containsKey("405"));
        if (!match.operation().publicAccess()) {
          assertTrue(responses.containsKey("401"));
          assertTrue(responses.containsKey("403"));
          assertTrue(responses.containsKey("503"));
        }
      }
    }
    Map<String, Set<String>> actual =
        operations.routes().stream()
            .collect(
                Collectors.toMap(Operations.Route::path, route -> route.operations().keySet()));
    assertEquals(expected, actual);
    assertEquals(13, operations.routes().size());
  }

  @Test
  void routingPrefersFixedPathsAndCapturesVariables() {
    Operations operations = new Operations();
    assertEquals(
        "searchVocabularies",
        operations.match("POST", "/v1/vocabularies/searches").operation().id());
    assertEquals(
        "downloadExternalVocabularyContent",
        operations.match("POST", "/v1/external-vocabularies/content").operation().id());
    Operations.Match match = operations.match("GET", "/v1/vocabularies/Health/versions/12");
    assertEquals("Health", match.variables().get("vocabularyName"));
    assertEquals("12", match.variables().get("version"));
    assertNull(operations.match("POST", "/v1/vocabularies/Health"));
    assertNull(operations.match("GET", "/v1/not-declared"));
    assertNull(operations.path("/v1/not-declared"));
    assertEquals(Operations.ResponseKind.YAML, Operations.ResponseKind.valueOf("YAML"));
  }

  @Test
  void decidedLimitsAndFormatsArePresent() {
    Map<String, Object> components = map(contract.get("components"));
    Map<String, Object> parameters = map(components.get("parameters"));
    Map<String, Object> schemas = map(components.get("schemas"));
    assertEquals(100, map(map(parameters.get("PageSizeQuery")).get("schema")).get("maximum"));
    Map<String, Object> nameFilter = map(map(parameters.get("VocabularyNameQuery")).get("schema"));
    assertEquals("^[A-Za-z0-9]+$", nameFilter.get("pattern"));
    assertEquals(RequestValidation.NAME_FILTER.pattern(), nameFilter.get("pattern"));
    Map<String, Object> createName =
        map(map(map(schemas.get("CreateVocabularyPayload")).get("properties")).get("name"));
    assertEquals(RequestValidation.NAME.pattern(), createName.get("pattern"));
    assertEquals(3, createName.get("minLength"));
    assertEquals(64, createName.get("maxLength"));
    assertEquals(1, nameFilter.get("minLength"));
    assertEquals(64, nameFilter.get("maxLength"));
    Map<String, Object> search = map(schemas.get("VocabularySearchRequest"));
    Map<String, Object> items = map(map(search.get("properties")).get("items"));
    assertEquals(1, items.get("minItems"));
    assertEquals(100, items.get("maxItems"));
    Map<String, Object> item = map(schemas.get("VocabularySearchItemRequest"));
    Map<String, Object> version = map(map(item.get("properties")).get("version"));
    assertEquals("int32", version.get("format"));
    assertEquals(1, version.get("minimum"));
    assertEquals(2147483647, version.get("maximum"));
    Map<String, Object> external = map(schemas.get("CreateExternalVocabularyPayload"));
    Map<String, Object> aliases = map(map(external.get("properties")).get("aliasUris"));
    assertEquals(20, aliases.get("maxItems"));
    assertEquals(true, aliases.get("uniqueItems"));
    for (String name :
        List.of(
            "CreateVocabularyPayload",
            "CreateNewVocabularyVersionPayload",
            "CreateExternalVocabularyPayload",
            "VocabularyStatusPatchRequest")) {
      assertEquals(false, map(schemas.get(name)).get("additionalProperties"), name);
    }
    for (String name : List.of("VocabularyMetadata", "VocabularyVersionMetadataResponse")) {
      Map<String, Object> schema = map(schemas.get(name));
      assertTrue(((List<?>) schema.get("required")).contains("createdBy"));
      assertTrue(((List<?>) schema.get("required")).contains("latestVersionHref"));
      assertNotEquals(
          true, map(map(schema.get("properties")).get("latestVersionHref")).get("nullable"));
    }
    assertTrue(
        ((List<?>) map(schemas.get("VocabularyVersionMetadataResponse")).get("required"))
            .contains("validationWarnings"));
    List<?> validationAllOf =
        (List<?>) map(schemas.get("VocabularyValidationProblem")).get("allOf");
    Map<String, Object> validationProperties = map(map(validationAllOf.get(1)).get("properties"));
    assertEquals(1000, map(validationProperties.get("issues")).get("maxItems"));
  }

  @Test
  void multipartAndSearchContractsCarryDecidedRules() {
    Map<String, Object> paths = paths();
    Map<String, Object> create = map(map(paths.get("/vocabularies")).get("post"));
    Map<String, Object> multipart =
        map(map(map(create.get("requestBody")).get("content")).get("multipart/form-data"));
    assertEquals(6291456, multipart.get("x-maximum-request-bytes"));
    assertEquals(64, multipart.get("x-maximum-parts"));
    assertEquals(
        "text/turtle",
        map(map(multipart.get("encoding")).get("vocabularyFile")).get("contentType"));
    Map<String, Object> json =
        map(
            map(map(map(map(paths.get("/vocabularies/searches")).get("post")).get("requestBody"))
                    .get("content"))
                .get("application/json"));
    assertEquals(1048576, json.get("x-maximum-request-bytes"));
    Map<String, Object> internalSearch =
        map(map(map(contract.get("components")).get("schemas")).get("VocabularySearchResponse"));
    assertEquals(true, internalSearch.get("x-no-paging-links"));
    Map<String, Object> externalSearch =
        map(
            map(map(map(paths.get("/external-vocabulary/searches")).get("post")).get("responses"))
                .get("200"));
    assertNotNull(externalSearch);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> paths() {
    return (Map<String, Object>) contract.get("paths");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> map(Object value) {
    return (Map<String, Object>) value;
  }
}
