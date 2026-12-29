package eu.simpl.vocabularymanager.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ValidationEngineTest {

    private static final String PREFIXES = "@prefix ex: <http://example.com/ns#> .\n"
            + "@prefix owl: <http://www.w3.org/2002/07/owl#> .\n"
            + "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n";

    private static ValidationResult check(String turtle) {
        TurtleDocument doc = TurtleDocument.parse(turtle.getBytes(StandardCharsets.UTF_8), "http://base.example/");
        ValidationResult result = new ValidationResult();
        ValidationEngine.checkSemantics(doc, result);
        return result;
    }

    @Test
    void cleanDocumentHasNoIssues() {
        ValidationResult result = check(PREFIXES + "ex:A a ex:Class .\nex:A ex:p \"value\" .\n");
        assertFalse(result.hasErrors());
        assertTrue(result.issues().isEmpty());
    }

    @Test
    void s6EmptyFileHasNoStatements() {
        ValidationResult result = check(PREFIXES);
        assertTrue(result.hasErrors());
        assertEquals(1, result.issues().size());
        assertEquals("Vocabulary contains no statements", result.issues().get(0).detail());
        assertEquals("document", result.issues().get(0).location());
    }

    @Test
    void s1LiteralValueForObjectProperty() {
        ValidationResult result = check(PREFIXES + "ex:p a owl:ObjectProperty .\nex:A ex:p \"literal\" .\n");
        assertEquals(1, result.issues().size());
        assertEquals("Literal value for object property", result.issues().get(0).detail());
        assertTrue(result.issues().get(0).location().startsWith("statement '"));
    }

    @Test
    void s1ObjectPropertyWithResourceValueIsFine() {
        ValidationResult result = check(PREFIXES + "ex:p a owl:ObjectProperty .\nex:A ex:p ex:B .\n");
        assertFalse(result.hasErrors());
    }

    @Test
    void s2ResourceValueForDatatypeProperty() {
        ValidationResult result = check(PREFIXES + "ex:q a owl:DatatypeProperty .\nex:A ex:q ex:B .\n");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Resource value for datatype property", result.issues().get(0).detail());
    }

    @Test
    void s2BlankNodeValueForDatatypeProperty() {
        ValidationResult result = check(PREFIXES + "ex:q a owl:DatatypeProperty .\nex:A ex:q _:b .\n");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Resource value for datatype property", result.issues().get(0).detail());
    }

    @Test
    void s2DatatypePropertyWithLiteralIsFine() {
        ValidationResult result = check(PREFIXES + "ex:q a owl:DatatypeProperty .\nex:A ex:q \"literal\" .\n");
        assertFalse(result.hasErrors());
    }

    @Test
    void s3PropertyDeclaredAsBoth() {
        ValidationResult result = check(PREFIXES + "ex:r a owl:ObjectProperty .\nex:r a owl:DatatypeProperty .\n");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Property declared as both object and datatype property",
                result.issues().get(0).detail());
        assertEquals(
                "resource '<http://example.com/ns#r>'", result.issues().get(0).location());
    }

    @Test
    void s4DuplicatePrefLabelSameLanguage() {
        ValidationResult result =
                check(PREFIXES + "ex:A skos:prefLabel \"one\"@en .\n" + "ex:A skos:prefLabel \"two\"@en .\n");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Duplicate preferred label for the same language",
                result.issues().get(0).detail());
        assertTrue(result.issues().get(0).location().contains("language 'en'"));
    }

    @Test
    void s4LanguageComparisonIsCaseInsensitive() {
        ValidationResult result =
                check(PREFIXES + "ex:A skos:prefLabel \"one\"@en .\n" + "ex:A skos:prefLabel \"two\"@EN .\n");
        assertEquals(1, result.issues().size());
    }

    @Test
    void s4DifferentLanguagesAreFine() {
        ValidationResult result =
                check(PREFIXES + "ex:A skos:prefLabel \"one\"@en .\n" + "ex:A skos:prefLabel \"two\"@nl .\n");
        assertFalse(result.hasErrors());
    }

    @Test
    void s4PlainLabelsCountAsSameLanguage() {
        ValidationResult result =
                check(PREFIXES + "ex:A skos:prefLabel \"one\" .\n" + "ex:A skos:prefLabel \"two\" .\n");
        assertEquals(1, result.issues().size());
        assertTrue(result.issues().get(0).location().contains("language 'none'"));
    }

    @Test
    void s5InstanceOfDisjointClasses() {
        ValidationResult result =
                check(PREFIXES + "ex:C1 owl:disjointWith ex:C2 .\n" + "ex:A a ex:C1 .\n" + "ex:A a ex:C2 .\n");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Resource is an instance of disjoint classes",
                result.issues().get(0).detail());
        assertEquals(
                "resource '<http://example.com/ns#A>'", result.issues().get(0).location());
    }

    @Test
    void s5DisjointDeclaredInReverseDirection() {
        ValidationResult result =
                check(PREFIXES + "ex:C2 owl:disjointWith ex:C1 .\n" + "ex:A a ex:C1 .\n" + "ex:A a ex:C2 .\n");
        assertEquals(1, result.issues().size());
    }

    @Test
    void s5SameClassTwiceIsFine() {
        ValidationResult result = check(PREFIXES + "ex:C1 owl:disjointWith ex:C2 .\nex:A a ex:C1 .\nex:A a ex:C1 .\n");
        assertFalse(result.hasErrors());
    }

    @Test
    void allRulesRunAndAllErrorsAreReturned() {
        ValidationResult result = check(PREFIXES
                + "ex:p a owl:ObjectProperty .\n"
                + "ex:q a owl:DatatypeProperty .\n"
                + "ex:A ex:p \"literal\" .\n"
                + "ex:A ex:q ex:B .\n");
        assertEquals(2, result.issues().size());
    }
}
