package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import be.simpl.vocabulary.Model.ReferenceTarget;
import be.simpl.vocabulary.Model.ValidationWarning;
import be.simpl.vocabulary.Model.VocabularyStatus;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ValidationServiceTest {
  private static final String BASE = "https://authority.example/vocabulary-manager";
  private VocabularyStore store;
  private ValidationService validation;

  @BeforeEach
  void setUp() {
    store = mock(VocabularyStore.class);
    when(store.resolveReferences(anyList())).thenReturn(List.of());
    validation = new ValidationService(store, BASE);
  }

  @Test
  void acceptsValidContentAndParsesRelativeIris() {
    byte[] content =
        """
        @prefix ex: <https://example.com/ns#> .
        ex:s ex:p ex:o .
        """
            .getBytes(StandardCharsets.UTF_8);
    assertTrue(
        validation
            .validateInternal(content, BASE + "/content/Health/versions/1", "Health")
            .isEmpty());
    ValidationService.ParsedContent parsed =
        validation.parse(
            "@prefix ex: <https://example.com/> . ex:s ex:p <relative> ."
                .getBytes(StandardCharsets.UTF_8),
            "https://example.com/root/file");
    assertEquals(1, parsed.model().size());
    assertEquals(1, parsed.prefixes().size());
    assertEquals("ex", parsed.prefixes().getFirst().prefix());
    assertTrue(
        parsed.model().getGraph().find().next().getObject().getURI().endsWith("/root/relative"));
    verify(store).resolveReferences(anyList());
  }

  @Test
  void readsSparqlPrefixesBaseDirectivesAndDefaultPrefixes() {
    String content =
        """
        BASE <https://example.com/root/>
        PREFIX ex: <ns#>
        @prefix : <other#> .
        ex:s ex:p ex:o .
        """;
    ValidationService.ParsedContent parsed =
        validation.parse(content.getBytes(StandardCharsets.UTF_8), "https://example.com/initial");
    assertEquals(2, parsed.prefixes().size());
    assertEquals("ns#", parsed.prefixes().get(0).namespace());
    assertEquals("https://example.com/root/ns#", parsed.prefixes().get(0).resolvedNamespace());
    assertEquals("", parsed.prefixes().get(1).prefix());
    assertEquals("https://example.com/root/other#", parsed.prefixes().get(1).resolvedNamespace());
  }

  @Test
  void rejectsEmptyInvalidUtf8AndMalformedTurtle() {
    Problems.ProblemException empty =
        assertThrows(
            Problems.ProblemException.class,
            () ->
                validation.validateInternal(
                    new byte[0], BASE + "/content/Health/versions/1", "Health"));
    assertEquals("document", empty.problem().issues().getFirst().location());
    assertThrows(
        Problems.ProblemException.class,
        () -> validation.validateExternal(new byte[0], "https://example.com/ns"));
    Problems.ProblemException utf8 =
        assertThrows(
            Problems.ProblemException.class,
            () -> validation.parse(new byte[] {(byte) 0xc3, (byte) 0x28}, "https://example.com"));
    assertTrue(utf8.problem().issues().getFirst().detail().contains("not UTF-8"));
    Problems.ProblemException syntax =
        assertThrows(
            Problems.ProblemException.class,
            () ->
                validation.parse(
                    "not turtle".getBytes(StandardCharsets.UTF_8), "https://example.com"));
    assertTrue(
        syntax
            .problem()
            .issues()
            .getFirst()
            .detail()
            .startsWith("Encountered invalid Turtle syntax"));
    assertTrue(syntax.problem().issues().getFirst().location().startsWith("line "));
  }

  @Test
  void reportsAllSemanticRulesAndNtTriplesLocations() {
    String content =
        """
        @prefix ex: <https://example.com/ns#> .
        @prefix owl: <http://www.w3.org/2002/07/owl#> .
        @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
        ex:p a owl:ObjectProperty, owl:DatatypeProperty .
        ex:d a owl:DatatypeProperty .
        ex:s ex:p "literal"@EN ; ex:d ex:o ; a ex:A, ex:B, ex:C .
        ex:A owl:disjointWith ex:B .
        ex:B owl:disjointWith ex:C .
        ex:s skos:prefLabel "one"@en, "two"@EN .
        ex:untagged skos:prefLabel "one", "two" .
        _:blank ex:p "blank" .
        [ ex:p "anonymous" ] .
        """;
    Problems.ProblemException exception =
        assertThrows(
            Problems.ProblemException.class,
            () ->
                validation.validateInternal(
                    content.getBytes(StandardCharsets.UTF_8),
                    BASE + "/content/Health/versions/1",
                    "Health"));
    String report =
        exception.problem().issues().stream()
            .map(Model.Issue::detail)
            .reduce("", (a, b) -> a + "\n" + b);
    assertTrue(report.contains("Literal value for object property"));
    assertTrue(report.contains("Resource value for datatype property"));
    assertTrue(report.contains("Property declared as both object and datatype property"));
    assertTrue(report.contains("Duplicate preferred label for the same language"));
    assertTrue(report.contains("Resource is an instance of disjoint classes"));
    String locations =
        exception.problem().issues().stream()
            .map(Model.Issue::location)
            .reduce("", (a, b) -> a + "\n" + b);
    assertTrue(
        locations.contains(
            "statement '<https://example.com/ns#s> <https://example.com/ns#p> \"literal\"@en'"),
        locations);
    assertTrue(
        locations.contains("statement '_:blank <https://example.com/ns#p> \"blank\"'"), locations);
    assertTrue(
        locations.contains("statement '[] <https://example.com/ns#p> \"anonymous\"'"), locations);
    assertTrue(locations.contains("language 'en'"));
    assertTrue(locations.contains("language 'none'"));
    assertEquals(
        1,
        exception.problem().issues().stream()
            .filter(issue -> issue.detail().equals("Resource is an instance of disjoint classes"))
            .count());
  }

  @Test
  void truncatesValidationReportsInFileOrder() {
    StringBuilder content =
        new StringBuilder(
            "@prefix ex: <https://example.com/ns#> .\n@prefix owl: <http://www.w3.org/2002/07/owl#> .\nex:p a owl:ObjectProperty .\n");
    for (int i = 0; i < 1001; i++) {
      content.append("ex:s").append(i).append(" ex:p \"literal\" .\n");
    }
    Problems.ProblemException exception =
        assertThrows(
            Problems.ProblemException.class,
            () ->
                validation.validateInternal(
                    content.toString().getBytes(StandardCharsets.UTF_8),
                    BASE + "/content/Health/versions/1",
                    "Health"));
    assertEquals(1000, exception.problem().issues().size());
    assertEquals(true, exception.problem().truncated());
    assertTrue(exception.problem().issues().getFirst().location().contains("ns#s0>"));
    assertTrue(exception.problem().issues().get(999).location().contains("ns#s999>"));
  }

  @Test
  void externalValidationChecksSyntaxButNotSemantics() {
    String content =
        """
        @prefix ex: <https://example.com/ns#> .
        @prefix owl: <http://www.w3.org/2002/07/owl#> .
        ex:p a owl:ObjectProperty .
        ex:s ex:p "literal" .
        """;
    validation.validateExternal(content.getBytes(StandardCharsets.UTF_8), "https://example.com/ns");
    verify(store, never()).resolveReferences(anyList());
  }

  @Test
  void reportsMissingInternalReferences() {
    String content =
        """
        @prefix latest: <https://authority.example/vocabulary-manager/content/Missing#> .
        @prefix version: <https://authority.example/vocabulary-manager/content/Absent/versions/2#> .
        @prefix ex: <https://example.com/ns#> .
        ex:s ex:p ex:o .
        """;
    Problems.ProblemException exception =
        assertThrows(
            Problems.ProblemException.class,
            () ->
                validation.validateInternal(
                    content.getBytes(StandardCharsets.UTF_8),
                    BASE + "/content/Health/versions/1",
                    "Health"));
    String details =
        exception.problem().issues().stream()
            .map(Model.Issue::detail)
            .reduce("", (a, b) -> a + "\n" + b);
    assertTrue(details.contains("Referenced internal vocabulary 'Missing' does not exist."));
    assertTrue(
        details.contains("Referenced internal vocabulary 'Absent' version 2 does not exist."));
    verify(store, times(1)).resolveReferences(anyList());
  }

  @Test
  void warnsForDeprecatedReferencesWithDecidedText() {
    String content =
        """
        @prefix old: <https://authority.example/vocabulary-manager/content/Legacy/versions/1#> .
        @prefix gone: <https://authority.example/vocabulary-manager/content/Gone/versions/4#> .
        @prefix ex: <https://example.com/ns#> .
        ex:s ex:p ex:o .
        """;
    when(store.resolveReferences(anyList()))
        .thenReturn(
            List.of(
                target(
                    "internal:Legacy/versions/1",
                    "Legacy",
                    1,
                    VocabularyStatus.DEPRECATED,
                    VocabularyStatus.ACTIVE,
                    3),
                target(
                    "internal:Gone/versions/4",
                    "Gone",
                    4,
                    VocabularyStatus.ACTIVE,
                    VocabularyStatus.DEPRECATED,
                    null)));
    List<ValidationWarning> warnings =
        validation.validateInternal(
            content.getBytes(StandardCharsets.UTF_8),
            BASE + "/content/Health/versions/2",
            "Health");
    assertEquals(2, warnings.size());
    assertTrue(warnings.get(0).description().contains("Use version 3, the latest ACTIVE version."));
    assertTrue(warnings.get(1).description().contains("The vocabulary 'Gone' is deprecated."));
    assertTrue(warnings.get(0).location().contains("prefix 'old'"));
  }

  @Test
  void doesNotRecommendTheSameVersion() {
    String content =
        "@prefix old: <"
            + BASE
            + "/content/Legacy/versions/1#> .\n@prefix ex: <https://example.com/ns#> .\nex:s ex:p ex:o .\n";
    when(store.resolveReferences(anyList()))
        .thenReturn(
            List.of(
                target(
                    "internal:Legacy/versions/1",
                    "Legacy",
                    1,
                    VocabularyStatus.DEPRECATED,
                    VocabularyStatus.ACTIVE,
                    1)));
    List<ValidationWarning> warnings =
        validation.validateInternal(
            content.getBytes(StandardCharsets.UTF_8),
            BASE + "/content/Health/versions/1",
            "Health");
    assertFalse(warnings.getFirst().description().contains("Use version"));
  }

  @Test
  void handlesExternalW3COwnRegisteredAndDuplicateNamespaces() {
    String content =
        """
        @prefix ext: <https://external.example/ns#> .
        @prefix extAgain: <https://external.example/ns#> .
        @prefix registered: <https://registered.example/ns#> .
        @prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .
        @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
        @prefix ex: <https://example.com/ns#> .
        ex:s ex:p ex:o .
        """;
    when(store.resolveReferences(anyList()))
        .thenReturn(
            List.of(
                target(
                    "external:https://registered.example/ns",
                    "Registered",
                    null,
                    VocabularyStatus.ACTIVE,
                    VocabularyStatus.ACTIVE,
                    null)));
    List<ValidationWarning> warnings =
        validation.validateInternal(
            content.getBytes(StandardCharsets.UTF_8),
            BASE + "/content/Health/versions/1",
            "Health");
    assertEquals(1, warnings.size());
    assertEquals("externalReferenceSkipped", warnings.getFirst().code());
    assertTrue(warnings.getFirst().location().contains("prefix 'ext'"));
    ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
    verify(store).resolveReferences(keys.capture());
    assertEquals(
        1,
        keys.getValue().stream()
            .filter(key -> key.equals("external:https://external.example/ns"))
            .count());
  }

  @Test
  void ignoresCurrentVocabularyAndAcceptsOtherPathsAsLatest() {
    String current =
        "@prefix self: <"
            + BASE
            + "/content/Health/versions/9#> .\n@prefix ex: <https://example.com/ns#> .\nex:s ex:p ex:o .\n";
    assertTrue(
        validation
            .validateInternal(
                current.getBytes(StandardCharsets.UTF_8),
                BASE + "/content/Health/versions/1",
                "Health")
            .isEmpty());
    String otherPath =
        "@prefix other: <"
            + BASE
            + "/content/Missing/anything#> .\n@prefix ex: <https://example.com/ns#> .\nex:s ex:p ex:o .\n";
    Problems.ProblemException exception =
        assertThrows(
            Problems.ProblemException.class,
            () ->
                validation.validateInternal(
                    otherPath.getBytes(StandardCharsets.UTF_8),
                    BASE + "/content/Health/versions/1",
                    "Health"));
    assertTrue(
        exception
            .problem()
            .issues()
            .getFirst()
            .detail()
            .contains("vocabulary 'Missing' does not exist"));
  }

  @Test
  void rejectsEveryInvalidInternalVersionShape() {
    for (String version :
        new String[] {"", "abc", "0", "2.0", "2147483648", "999999999999999999999"}) {
      String content =
          "@prefix bad: <"
              + BASE
              + "/content/Health/versions/"
              + version
              + "#> .\n@prefix ex: <https://example.com/ns#> .\nex:s ex:p ex:o .\n";
      Problems.ProblemException exception =
          assertThrows(
              Problems.ProblemException.class,
              () ->
                  validation.validateInternal(
                      content.getBytes(StandardCharsets.UTF_8),
                      BASE + "/content/Other/versions/1",
                      "Other"),
              version);
      assertTrue(
          exception
              .problem()
              .issues()
              .getFirst()
              .detail()
              .contains("version " + version + " does not exist"));
    }
  }

  @Test
  void treatsInvalidNamesAsExternalAndPreservesDeclaredRelativeNamespace() {
    String invalidName =
        "@prefix bad: <"
            + BASE
            + "/content/lower#> .\n@prefix ex: <https://example.com/ns#> .\nex:s ex:p ex:o .\n";
    List<ValidationWarning> warnings =
        validation.validateInternal(
            invalidName.getBytes(StandardCharsets.UTF_8),
            BASE + "/content/Health/versions/1",
            "Health");
    assertEquals("externalReferenceSkipped", warnings.getFirst().code());
    String relative =
        "@prefix rel: <ns#> .\n@prefix ex: <https://example.com/ns#> .\nex:s ex:p ex:o .\n";
    warnings =
        validation.validateInternal(
            relative.getBytes(StandardCharsets.UTF_8), "https://example.com/root/file", "Health");
    assertTrue(warnings.getFirst().location().contains("'ns#'"), warnings.toString());
    assertFalse(warnings.getFirst().description().contains("https://example.com/root/ns#"));
  }

  private static ReferenceTarget target(
      String key,
      String name,
      Integer version,
      VocabularyStatus status,
      VocabularyStatus vocabularyStatus,
      Integer latestActive) {
    return new ReferenceTarget(
        key, "internal", name, version, status, vocabularyStatus, version, latestActive);
  }
}
