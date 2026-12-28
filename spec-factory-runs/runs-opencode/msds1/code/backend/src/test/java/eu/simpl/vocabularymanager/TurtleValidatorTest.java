package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.validation.ParsedTurtle;
import eu.simpl.vocabularymanager.validation.PrefixDeclaration;
import eu.simpl.vocabularymanager.validation.ReferenceData;
import eu.simpl.vocabularymanager.validation.ReferenceRequirements;
import eu.simpl.vocabularymanager.validation.TurtleSyntaxException;
import eu.simpl.vocabularymanager.validation.TurtleValidator;
import eu.simpl.vocabularymanager.validation.ValidationOutcome;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TurtleValidatorTest {
  private static final String BASE = "https://authority.example/vocabulary-manager";
  private final TurtleValidator validator = new TurtleValidator(BASE);

  private ParsedTurtle parse(String turtle) throws Exception {
    return validator.parse(
        turtle.getBytes(StandardCharsets.UTF_8), BASE + "/content/Self/versions/1");
  }

  @Test
  void parsesTurtleAndPrefixes() throws Exception {
    ParsedTurtle p =
        parse(
            "@prefix ex: <http://example.org/> .\n"
                + "PREFIX skos: <http://www.w3.org/2004/02/skos/core#>\n"
                + "ex:a a skos:Concept ; skos:prefLabel \"A\"@en .\n");
    assertThat(p.triples()).hasSize(2);
    assertThat(p.prefixes()).extracting(PrefixDeclaration::prefix).contains("ex", "skos");
    assertThat(p.model().size()).isEqualTo(2);
  }

  @Test
  void syntaxErrorCarriesFirstLineAndColumn() {
    assertThatThrownBy(() -> parse("@prefix ex: <http://x/> .\nex:a ex:b .\n"))
        .isInstanceOf(TurtleSyntaxException.class)
        .satisfies(
            e -> {
              TurtleSyntaxException t = (TurtleSyntaxException) e;
              assertThat(t.line()).isGreaterThanOrEqualTo(1);
            });
    Dtos.Issue issue = validator.syntaxIssue(new TurtleSyntaxException("broken", 3, 7));
    assertThat(issue.detail()).startsWith("Encountered invalid Turtle syntax");
    assertThat(issue.location()).isEqualTo("line 3, column 7");
    Dtos.Issue noLoc = validator.syntaxIssue(new TurtleSyntaxException("broken", -1, -1));
    assertThat(noLoc.location()).isEqualTo("document");
    Dtos.Issue neg = validator.syntaxIssue(new TurtleSyntaxException("broken", 2, -5));
    assertThat(neg.location()).isEqualTo("line 2, column 0");
  }

  @Test
  void semanticS1S2S3S4S5S6() throws Exception {
    // S1, S2, S3
    ParsedTurtle s1 =
        parse(
            "@prefix owl: <http://www.w3.org/2002/07/owl#> .\n"
                + "@prefix ex: <http://example.org/> .\n"
                + "ex:p a owl:ObjectProperty, owl:DatatypeProperty .\n"
                + "ex:a ex:p \"literal\" .\n"
                + "ex:b ex:q ex:o .\n"
                + "ex:q a owl:DatatypeProperty .\n");
    List<Dtos.Issue> e1 = validator.semanticStructureErrors(s1, false);
    assertThat(e1)
        .extracting(Dtos.Issue::detail)
        .contains(
            "Property declared as both object and datatype property",
            "Literal value for object property",
            "Resource value for datatype property");
    assertThat(e1)
        .anySatisfy(i -> assertThat(i.location()).startsWith("statement '<http://example.org/a>"));
    assertThat(e1)
        .anySatisfy(i -> assertThat(i.location()).isEqualTo("resource '<http://example.org/p>'"));

    // S4: duplicate language tag case-insensitive; untagged counts as one language (D53, D142)
    ParsedTurtle s4 =
        parse(
            "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
                + "@prefix ex: <http://example.org/> .\n"
                + "ex:a skos:prefLabel \"A\"@EN, \"B\"@en .\n"
                + "ex:b skos:prefLabel \"A\", \"B\" .\n"
                + "ex:c skos:prefLabel \"A\"@en, \"B\" .\n");
    List<Dtos.Issue> e4 = validator.semanticStructureErrors(s4, false);
    assertThat(e4).hasSize(2);
    assertThat(e4).anySatisfy(i -> assertThat(i.location()).contains("language 'en'"));
    assertThat(e4).anySatisfy(i -> assertThat(i.location()).contains("language 'none'"));

    // S5: one issue per resource whatever the disjoint pairs (D143)
    ParsedTurtle s5 =
        parse(
            "@prefix owl: <http://www.w3.org/2002/07/owl#> .\n"
                + "@prefix ex: <http://example.org/> .\n"
                + "ex:A owl:disjointWith ex:B .\n"
                + "ex:B owl:disjointWith ex:C .\n"
                + "ex:x a ex:A, ex:B, ex:C .\n");
    List<Dtos.Issue> e5 = validator.semanticStructureErrors(s5, false);
    assertThat(e5).hasSize(1);
    assertThat(e5.get(0).detail()).isEqualTo("Resource is an instance of disjoint classes");
    assertThat(e5.get(0).location()).isEqualTo("resource '<http://example.org/x>'");

    // S6 empty
    ParsedTurtle empty = parse("@prefix ex: <http://example.org/> .\n");
    List<Dtos.Issue> e6 = validator.semanticStructureErrors(empty, false);
    assertThat(e6).hasSize(1);
    assertThat(e6.get(0).detail()).isEqualTo("Vocabulary contains no statements");
    assertThat(e6.get(0).location()).isEqualTo("document");
    assertThat(validator.semanticStructureErrors(empty, true)).hasSize(1);
    // External mode allows arbitrary structure and no semantic checks.
    assertThat(validator.semanticStructureErrors(s1, true)).isEmpty();
  }

  @Test
  void literalNTriplesLocations() throws Exception {
    ParsedTurtle p =
        parse(
            "@prefix owl: <http://www.w3.org/2002/07/owl#> .\n"
                + "@prefix ex: <http://example.org/> .\n"
                + "ex:p a owl:ObjectProperty .\n"
                + "ex:d a owl:DatatypeProperty .\n"
                + "ex:a ex:p \"line1\\nline2\"@en .\n"
                + "ex:b ex:p \"typed\"^^<http://www.w3.org/2001/XMLSchema#int> .\n"
                + "_:bn ex:p \"plain\" .\n"
                + "ex:c ex:d [ ex:q ex:o ] .\n");
    List<Dtos.Issue> errors = validator.semanticStructureErrors(p, false);
    assertThat(errors).hasSize(4);
    assertThat(errors.get(0).location()).contains("\"line1\\nline2\"@en");
    assertThat(errors.get(1).location())
        .contains("\"typed\"^^<http://www.w3.org/2001/XMLSchema#int>");
    assertThat(errors.get(2).location()).startsWith("statement '_:bn <http://example.org/p>");
    // anonymous blank node renders as [] (D199)
    assertThat(errors.get(3).location()).contains("[]").doesNotContain("genid");
  }

  @Test
  void extractReferences() throws Exception {
    ParsedTurtle p =
        parse(
            "@prefix ex: <http://example.org/> .\n"
                + "@prefix self: <"
                + BASE
                + "/content/Self/versions/1> .\n"
                + "@prefix own: <http://example.org/> .\n"
                + "@prefix ext: <http://external.example/ns#> .\n"
                + "@prefix ext2: <http://external.example/ns/> .\n"
                + "@prefix w3c: <http://www.w3.org/2004/02/skos/core> .\n"
                + "@prefix latest: <"
                + BASE
                + "/content/Health> .\n"
                + "@prefix latest2: <"
                + BASE
                + "/content/Health#x> .\n"
                + "@prefix ver: <"
                + BASE
                + "/content/Health/versions/2> .\n"
                + "@prefix badver: <"
                + BASE
                + "/content/Health/versions/x> .\n"
                + "@prefix emptyver: <"
                + BASE
                + "/content/Health/versions/> .\n"
                + "@prefix other: <"
                + BASE
                + "/content/Health/anything> .\n"
                + "@prefix badname: <"
                + BASE
                + "/content/health> .\n"
                + "ex:s ex:p ex:o .\n");
    ReferenceRequirements req =
        validator.extractReferences(p, BASE + "/content/Self/versions/1", "Self");
    assertThat(req.internalReferences())
        .extracting(ReferenceRequirements.InternalReference::name)
        .containsOnly("Health");
    assertThat(req.internalReferences())
        .anySatisfy(r -> assertThat(r.version()).isNull())
        .anySatisfy(r -> assertThat(r.version()).isEqualTo(2))
        .anySatisfy(r -> assertThat(r.badVersion()).isTrue())
        .anySatisfy(r -> assertThat(r.versionText()).isEmpty())
        .anySatisfy(r -> assertThat(r.versionText()).isEqualTo("x"));
    // External namespace declared twice counts once; W3C and own namespace ignored.
    assertThat(req.externalReferences())
        .extracting(ReferenceRequirements.ExternalReference::normalizedKey)
        .containsExactly("http://external.example/ns", BASE + "/content/health");
    assertThat(req.externalLookupKeys())
        .containsExactly("http://external.example/ns", BASE + "/content/health");
  }

  @Test
  void relativeNamespaceResolvesAgainstBaseAndSelfIgnored() throws Exception {
    ParsedTurtle p =
        parse(
            "@prefix rel: <../../Other> .\n"
                + "@prefix self: <../Self/versions/2> .\n"
                + "PREFIX ex: <http://example.org/>\n"
                + "ex:a ex:b ex:c .\n");
    ReferenceRequirements req =
        validator.extractReferences(p, BASE + "/content/Self/versions/1", "Self");
    assertThat(req.internalReferences()).hasSize(1);
    assertThat(req.internalReferences().get(0).name()).isEqualTo("Other");
  }

  @Test
  void evaluateReferencesWarningsAndErrors() {
    PrefixDeclaration pd = new PrefixDeclaration("h", BASE + "/content/Health/versions/1#");
    PrefixDeclaration pdKnown = new PrefixDeclaration("k", "http://known");
    PrefixDeclaration pdUnknown = new PrefixDeclaration("u", "http://unknown");
    ReferenceRequirements req =
        new ReferenceRequirements(
            List.of(
                new ReferenceRequirements.InternalReference("Health", 1, "1", false, pd),
                new ReferenceRequirements.InternalReference("Missing", null, null, false, pd),
                new ReferenceRequirements.InternalReference("MissingV", 3, "3", false, pd),
                new ReferenceRequirements.InternalReference("BadV", null, "x", true, pd)),
            List.of(
                new ReferenceRequirements.ExternalReference("http://known", pdKnown),
                new ReferenceRequirements.ExternalReference("http://unknown", pdUnknown)),
            List.of("http://known"));
    ReferenceData data =
        new ReferenceData(
            Map.of("Health", new ReferenceData.VocabInfo("Health", 2, "ACTIVE", "DEPRECATED", 2)),
            Map.of(
                "Health",
                Map.of(
                    1, new ReferenceData.VersionInfo("Health", 1, "DEPRECATED", "ACTIVE", 2, 2))),
            Set.of("http://known"));
    ValidationOutcome out = validator.evaluateReferences(req, data, List.of());
    assertThat(out.totalErrors()).isEqualTo(3);
    assertThat(out.errors())
        .extracting(Dtos.Issue::detail)
        .contains(
            "Referenced internal vocabulary 'Missing' does not exist.",
            "Referenced internal vocabulary 'MissingV' version 3 does not exist.",
            "Referenced internal vocabulary 'BadV' version x does not exist.");
    assertThat(out.warnings()).hasSize(2);
    assertThat(out.warnings())
        .anySatisfy(
            w -> {
              assertThat(w.code()).isEqualTo("deprecatedVocabularyReference");
              assertThat(w.description())
                  .isEqualTo(
                      "Referenced internal vocabulary 'Health' version 1 is deprecated. Use version 2, the latest ACTIVE version.");
              assertThat(w.location()).startsWith("prefix 'h' ->");
            });
    assertThat(out.warnings())
        .anySatisfy(
            w -> {
              assertThat(w.code()).isEqualTo("externalReferenceSkipped");
              assertThat(w.description()).contains("http://unknown");
            });
  }

  @Test
  void deprecatedVocabularyGetsNoRecommendation() {
    PrefixDeclaration pd = new PrefixDeclaration("h", BASE + "/content/Health#");
    ReferenceRequirements req =
        new ReferenceRequirements(
            List.of(new ReferenceRequirements.InternalReference("Health", 1, "1", false, pd)),
            List.of(),
            List.of());
    ReferenceData data =
        new ReferenceData(
            Map.of("Health", new ReferenceData.VocabInfo("Health", 2, "DEPRECATED", "ACTIVE", 2)),
            Map.of(
                "Health",
                Map.of(
                    1, new ReferenceData.VersionInfo("Health", 1, "ACTIVE", "DEPRECATED", 2, 2))),
            Set.of());
    ValidationOutcome out = validator.evaluateReferences(req, data, List.of());
    assertThat(out.warnings()).hasSize(1);
    assertThat(out.warnings().get(0).description())
        .isEqualTo(
            "Referenced internal vocabulary 'Health' version 1 is deprecated. The vocabulary 'Health' is deprecated.");
  }

  @Test
  void latestVersionReferenceUsesLatestStatus() {
    PrefixDeclaration pd = new PrefixDeclaration("h", BASE + "/content/Health#");
    ReferenceRequirements req =
        new ReferenceRequirements(
            List.of(new ReferenceRequirements.InternalReference("Health", null, null, false, pd)),
            List.of(),
            List.of());
    ReferenceData data =
        new ReferenceData(
            Map.of("Health", new ReferenceData.VocabInfo("Health", 2, "ACTIVE", "DEPRECATED", 1)),
            Map.of(),
            Set.of());
    ValidationOutcome out = validator.evaluateReferences(req, data, List.of());
    assertThat(out.warnings()).hasSize(1);
    assertThat(out.warnings().get(0).description())
        .isEqualTo(
            "Referenced internal vocabulary 'Health' version 2 is deprecated. Use version 1, the latest ACTIVE version.");
  }

  @Test
  void truncatesOverOneThousandErrors() {
    List<Dtos.Issue> base = new ArrayList<>();
    for (int i = 0; i < 1001; i++) {
      base.add(eu.simpl.vocabularymanager.api.ProblemFactory.schemaIssue("body", "x", "d" + i));
    }
    ValidationOutcome out =
        validator.evaluateReferences(
            new ReferenceRequirements(List.of(), List.of(), List.of()),
            new ReferenceData(Map.of(), Map.of(), Set.of()),
            base);
    assertThat(out.errors()).hasSize(1000);
    assertThat(out.totalErrors()).isEqualTo(1001);
    assertThat(out.truncated()).isTrue();
  }
}
