package eu.simpl.vocabulary.validation;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.Problems;
import java.util.ArrayList;
import java.util.List;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.graph.Triple;
import org.junit.jupiter.api.Test;

class SemanticValidatorTest {

    private static final String RDF_TYPE = "http://www.w3.org/1999/02/22-rdf-syntax-ns#type";
    private static final String OWL = "http://www.w3.org/2002/07/owl#";
    private static final String SKOS_PREF_LABEL = "http://www.w3.org/2004/02/skos/core#prefLabel";

    private final SemanticValidator validator = new SemanticValidator();

    private static Node uri(String iri) {
        return NodeFactory.createURI(iri);
    }

    private static Triple triple(String subject, String predicate, Node object) {
        return Triple.create(uri(subject), uri(predicate), object);
    }

    private static TurtleSyntax.Parsed parsed(List<Triple> triples) {
        return new TurtleSyntax.Parsed(triples, List.of());
    }

    private static void assertInvalidInput(Issue issue, String detail, String location) {
        assertThat(issue.type()).isEqualTo(Problems.INVALID_INPUT);
        assertThat(issue.href())
                .isEqualTo("https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html");
        assertThat(issue.title()).isEqualTo("Invalid input");
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("vocabularyFile");
        assertThat(issue.value()).isNull();
        assertThat(issue.detail()).isEqualTo(detail);
        assertThat(issue.location()).isEqualTo(location);
    }

    // S1: a literal is the object of a property declared owl:ObjectProperty.

    @Test
    void s1LiteralObjectOfAnObjectProperty() {
        List<Triple> triples = List.of(
                triple("http://ex/p", RDF_TYPE, uri(OWL + "ObjectProperty")),
                triple("http://ex/s", "http://ex/p", NodeFactory.createLiteralLang("v", "en")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(1);
        assertInvalidInput(issues.get(0), "Literal value for object property",
                "statement '<http://ex/s> <http://ex/p> \"v\"@en'");
    }

    @Test
    void s1DoesNotFireForUndeclaredPropertiesOrValidUsages() {
        List<Triple> triples = List.of(
                triple("http://ex/dp", RDF_TYPE, uri(OWL + "DatatypeProperty")),
                triple("http://ex/op", RDF_TYPE, uri(OWL + "ObjectProperty")),
                triple("http://ex/s", "http://ex/dp", NodeFactory.createLiteralString("v")),
                triple("http://ex/s", "http://ex/undeclared", NodeFactory.createLiteralString("v")),
                triple("http://ex/s", "http://ex/op", uri("http://ex/o")));

        assertThat(validator.validate(parsed(triples))).isEmpty();
    }

    // S2: an IRI or blank node is the object of a property declared owl:DatatypeProperty.

    @Test
    void s2ResourceObjectOfADatatypeProperty() {
        List<Triple> triples = List.of(
                triple("http://ex/p", RDF_TYPE, uri(OWL + "DatatypeProperty")),
                triple("http://ex/s", "http://ex/p", uri("http://ex/o")),
                triple("http://ex/s2", "http://ex/p", NodeFactory.createBlankNode("b0")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(2);
        assertInvalidInput(issues.get(0), "Resource value for datatype property",
                "statement '<http://ex/s> <http://ex/p> <http://ex/o>'");
        assertInvalidInput(issues.get(1), "Resource value for datatype property",
                "statement '<http://ex/s2> <http://ex/p> _:b0'");
    }

    // S3: one IRI declared both owl:ObjectProperty and owl:DatatypeProperty.

    @Test
    void s3PropertyDeclaredBothWaysWithObjectPropertyFirst() {
        List<Triple> triples = List.of(
                triple("http://ex/p", RDF_TYPE, uri(OWL + "ObjectProperty")),
                triple("http://ex/p", RDF_TYPE, uri(OWL + "DatatypeProperty")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(1);
        assertInvalidInput(issues.get(0), "Property declared as both object and datatype property",
                "resource '<http://ex/p>'");
    }

    @Test
    void s3PropertyDeclaredBothWaysWithDatatypePropertyFirst() {
        // D144: one S3 issue per property, independent of the declaration order.
        List<Triple> triples = List.of(
                triple("http://ex/p", RDF_TYPE, uri(OWL + "DatatypeProperty")),
                triple("http://ex/p", RDF_TYPE, uri(OWL + "ObjectProperty")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(1);
        assertInvalidInput(issues.get(0), "Property declared as both object and datatype property",
                "resource '<http://ex/p>'");
    }

    @Test
    void s3DoesNotFireForSingleDeclarations() {
        List<Triple> triples = List.of(
                triple("http://ex/op", RDF_TYPE, uri(OWL + "ObjectProperty")),
                triple("http://ex/op", RDF_TYPE, uri(OWL + "ObjectProperty")),
                triple("http://ex/dp", RDF_TYPE, uri(OWL + "DatatypeProperty")));

        assertThat(validator.validate(parsed(triples))).isEmpty();
    }

    @Test
    void declarationsAndDisjointDeclarationsWithNonUriPartsAreIgnored() {
        List<Triple> triples = List.of(
                Triple.create(NodeFactory.createBlankNode("s"), uri(RDF_TYPE), uri(OWL + "ObjectProperty")),
                triple("http://ex/p", RDF_TYPE, NodeFactory.createLiteralString("ObjectProperty")),
                Triple.create(NodeFactory.createBlankNode("a"), uri(OWL + "disjointWith"), uri("http://ex/B")),
                triple("http://ex/A", OWL + "disjointWith", NodeFactory.createBlankNode("b")),
                triple("http://ex/s", "http://ex/p", NodeFactory.createLiteralString("v")));

        assertThat(validator.validate(parsed(triples))).isEmpty();
    }

    // S4: two skos:prefLabel values with the same language tag on one subject.

    @Test
    void s4DuplicatePrefLabelInTheSameLanguage() {
        List<Triple> triples = List.of(
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("a", "en")),
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("b", "en")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(1);
        assertInvalidInput(issues.get(0), "Duplicate preferred label for the same language",
                "resource '<http://ex/s>', language 'en'");
    }

    @Test
    void s4LanguageTagsAreComparedCaseInsensitively() {
        List<Triple> triples = List.of(
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("a", "EN")),
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("b", "en")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).location()).isEqualTo("resource '<http://ex/s>', language 'en'");
    }

    @Test
    void s4UntaggedLabelsShareTheNoneLanguage() {
        List<Triple> triples = List.of(
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralString("a")),
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralString("b")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).location()).isEqualTo("resource '<http://ex/s>', language 'none'");
    }

    @Test
    void s4DifferentLanguagesAndSubjectsAreFine() {
        List<Triple> triples = List.of(
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("a", "en")),
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("b", "fr")),
                triple("http://ex/s2", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("c", "en")));

        assertThat(validator.validate(parsed(triples))).isEmpty();
    }

    @Test
    void s4ReportsOneIssuePerLanguageAndSubject() {
        List<Triple> triples = List.of(
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("a", "en")),
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("b", "en")),
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("c", "fr")),
                triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("d", "fr")),
                triple("http://ex/s2", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("e", "en")),
                triple("http://ex/s2", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("f", "en")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(3);
        assertThat(issues.get(0).location()).isEqualTo("resource '<http://ex/s>', language 'en'");
        assertThat(issues.get(1).location()).isEqualTo("resource '<http://ex/s>', language 'fr'");
        assertThat(issues.get(2).location()).isEqualTo("resource '<http://ex/s2>', language 'en'");
    }

    @Test
    void s4IgnoresNonLiteralLabels() {
        List<Triple> triples = List.of(
                triple("http://ex/s", SKOS_PREF_LABEL, uri("http://ex/label")),
                triple("http://ex/s", SKOS_PREF_LABEL, uri("http://ex/label2")));

        assertThat(validator.validate(parsed(triples))).isEmpty();
    }

    // S5: one resource typed with two classes the file declares owl:disjointWith.

    @Test
    void s5InstanceOfTwoDisjointClasses() {
        List<Triple> triples = List.of(
                triple("http://ex/A", OWL + "disjointWith", uri("http://ex/B")),
                triple("http://ex/r", RDF_TYPE, uri("http://ex/A")),
                triple("http://ex/r", RDF_TYPE, uri("http://ex/B")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(1);
        assertInvalidInput(issues.get(0), "Resource is an instance of disjoint classes",
                "resource '<http://ex/r>'");
    }

    @Test
    void s5DisjointDeclarationWorksInTheReverseDirection() {
        List<Triple> triples = List.of(
                triple("http://ex/B", OWL + "disjointWith", uri("http://ex/A")),
                triple("http://ex/r", RDF_TYPE, uri("http://ex/A")),
                triple("http://ex/r", RDF_TYPE, uri("http://ex/B")));

        assertThat(validator.validate(parsed(triples))).hasSize(1);
    }

    @Test
    void s5SingleClassOrNonDisjointClassesAreFine() {
        List<Triple> triples = List.of(
                triple("http://ex/A", OWL + "disjointWith", uri("http://ex/B")),
                triple("http://ex/r", RDF_TYPE, uri("http://ex/A")),
                triple("http://ex/r2", RDF_TYPE, uri("http://ex/A")),
                triple("http://ex/r2", RDF_TYPE, uri("http://ex/C")));

        assertThat(validator.validate(parsed(triples))).isEmpty();
    }

    @Test
    void s5IgnoresDisjointDeclarationsWithNonUriObjects() {
        List<Triple> triples = List.of(
                triple("http://ex/A", OWL + "disjointWith", NodeFactory.createLiteralString("B")),
                triple("http://ex/r", RDF_TYPE, uri("http://ex/A")),
                triple("http://ex/r", RDF_TYPE, uri("http://ex/B")));

        assertThat(validator.validate(parsed(triples))).isEmpty();
    }

    // S6: the file holds no triples.

    @Test
    void s6EmptyFileHasNoStatements() {
        List<Issue> issues = validator.validate(parsed(List.of()));

        assertThat(issues).hasSize(1);
        assertInvalidInput(issues.get(0), "Vocabulary contains no statements", "document");
    }

    // All rules run, issues are grouped by rule in file order within each rule.

    @Test
    void allRulesRunAndIssuesAreGroupedByRule() {
        List<Triple> triples = new ArrayList<>();
        triples.add(triple("http://ex/op", RDF_TYPE, uri(OWL + "ObjectProperty")));
        triples.add(triple("http://ex/dp", RDF_TYPE, uri(OWL + "DatatypeProperty")));
        triples.add(triple("http://ex/s", "http://ex/op", NodeFactory.createLiteralString("lit")));
        triples.add(triple("http://ex/s", "http://ex/dp", uri("http://ex/o")));
        triples.add(triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("a", "en")));
        triples.add(triple("http://ex/s", SKOS_PREF_LABEL, NodeFactory.createLiteralLang("b", "en")));

        List<Issue> issues = validator.validate(parsed(triples));

        assertThat(issues).hasSize(3);
        assertThat(issues.get(0).detail()).isEqualTo("Literal value for object property");
        assertThat(issues.get(1).detail()).isEqualTo("Resource value for datatype property");
        assertThat(issues.get(2).detail()).isEqualTo("Duplicate preferred label for the same language");
    }
}
