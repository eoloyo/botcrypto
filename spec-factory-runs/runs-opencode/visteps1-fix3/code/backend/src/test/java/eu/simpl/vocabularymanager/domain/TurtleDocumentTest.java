package eu.simpl.vocabularymanager.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.graph.Triple;
import org.apache.jena.riot.RiotException;
import org.junit.jupiter.api.Test;

class TurtleDocumentTest {

    private static final String BASE = "http://base.example/dir/";

    private static TurtleDocument parse(String turtle) {
        return TurtleDocument.parse(turtle.getBytes(StandardCharsets.UTF_8), BASE);
    }

    @Test
    void parsesTriplesInFileOrder() {
        TurtleDocument doc = parse("@prefix ex: <http://example.com/ns#> .\n"
                + "ex:A a ex:Class .\n"
                + "ex:A ex:p \"literal\" .\n"
                + "ex:B ex:p ex:A .\n"
                + "_:b1 ex:p \"blank\" .\n");
        assertFalse(doc.hasSyntaxError());
        assertNull(doc.syntaxError());
        assertEquals(4, doc.triples().size());
        assertEquals(
                "http://example.com/ns#A", doc.triples().get(0).getSubject().getURI());
        assertEquals(
                "http://example.com/ns#B", doc.triples().get(2).getSubject().getURI());
    }

    @Test
    void collectsPrefixesAsWritten() {
        TurtleDocument doc = parse("@prefix ex: <http://example.com/ns#> .\n"
                + "PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .\n"
                + "ex:A a ex:Class .\n");
        List<TurtleDocument.PrefixDecl> prefixes = doc.prefixes();
        assertEquals(2, prefixes.size());
        assertEquals("ex", prefixes.get(0).prefix());
        assertEquals("http://example.com/ns#", prefixes.get(0).declared());
        assertEquals("http://example.com/ns#", prefixes.get(0).resolved());
        assertEquals("rdf", prefixes.get(1).prefix());
        assertTrue(prefixes.get(0).position() < prefixes.get(1).position());
    }

    @Test
    void resolvesRelativePrefixAgainstBase() {
        TurtleDocument doc = parse("@prefix ex: <ns#> .\nex:A a ex:B .\n");
        assertEquals(1, doc.prefixes().size());
        assertEquals("ns#", doc.prefixes().get(0).declared());
        assertEquals("http://base.example/dir/ns#", doc.prefixes().get(0).resolved());
    }

    @Test
    void distinctPrefixesKeepsFirstDeclarationPerResolvedNamespace() {
        TurtleDocument doc = parse("@prefix a: <http://example.com/ns#> .\n"
                + "@prefix b: <http://example.com/ns#> .\n"
                + "@prefix c: <http://other.example/ns#> .\n"
                + "a:A a c:B .\n");
        List<TurtleDocument.PrefixDecl> distinct = doc.distinctPrefixes();
        assertEquals(2, distinct.size());
        assertEquals("a", distinct.get(0).prefix());
        assertEquals("c", distinct.get(1).prefix());
    }

    @Test
    void subjectIrisSkipsBlankNodes() {
        TurtleDocument doc = parse("@prefix ex: <http://example.com/ns#> .\nex:A ex:p ex:B .\n_:b ex:p ex:A .\n");
        assertEquals(List.of("http://example.com/ns#A"), doc.subjectIris());
    }

    @Test
    void syntaxErrorIsCapturedNotThrown() {
        TurtleDocument doc = parse("@prefix ex: <http://example.com/ns#> .\nex:A ex:p .\n");
        assertTrue(doc.hasSyntaxError());
        assertNotNull(doc.syntaxError());
    }

    @Test
    void garbageIsASyntaxError() {
        TurtleDocument doc = parse("{{{ not turtle");
        assertTrue(doc.hasSyntaxError());
    }

    @Test
    void syntaxIssueFromParseExceptionHasLineAndColumn() {
        TurtleDocument doc = parse("@prefix ex: <http://example.com/ns#> .\nex:A ex:p .\n");
        ValidationResult.Issue issue = TurtleDocument.syntaxIssue(doc.syntaxError());
        assertTrue(issue.detail().startsWith("Encountered invalid Turtle syntax."));
        assertTrue(issue.location().startsWith("line 2"), issue.location());
        assertTrue(issue.location().contains("column"), issue.location());
        assertEquals(0, issue.position());
    }

    @Test
    void syntaxIssueFromPlainMessageExtractsLineAndColumn() {
        ValidationResult.Issue issue = TurtleDocument.syntaxIssue(new RiotException("bad triple at Line: 3, Col: 7"));
        assertEquals("line 3, column 7", issue.location());
    }

    @Test
    void syntaxIssueWithoutPositionFallsBackToLineOne() {
        ValidationResult.Issue issue = TurtleDocument.syntaxIssue(new RiotException("boom"));
        assertEquals("line 1", issue.location());
    }

    @Test
    void syntaxIssueWithNullMessage() {
        ValidationResult.Issue issue = TurtleDocument.syntaxIssue(new RiotException((String) null));
        assertEquals("line 1", issue.location());
        assertTrue(issue.detail().startsWith("Encountered invalid Turtle syntax."));
    }

    @Test
    void syntaxIssueWithOverflowingPositionDigitsDoesNotThrow() {
        // A digit run in the parser message that overflows a long must not fail the request.
        ValidationResult.Issue issue = TurtleDocument.syntaxIssue(
                new RiotException("bad triple at Line: 99999999999999999999999, Col: 88888888888888888888"));
        assertEquals("line 1", issue.location());
    }

    @Test
    void resolveHandlesAbsoluteAndBrokenUris() {
        assertEquals("http://base.example/dir/ns#", TurtleDocument.resolve(BASE, "ns#"));
        assertEquals("http://absolute.example/x", TurtleDocument.resolve(BASE, "http://absolute.example/x"));
        assertEquals("ns#", TurtleDocument.resolve("::bad base::", "ns#"));
    }

    @Test
    void nodeTextRendersUriBlankAndLiteral() {
        Set<String> fileLabels = Set.of("b1");
        assertEquals(
                "<http://example.com/A>",
                TurtleDocument.nodeText(NodeFactory.createURI("http://example.com/A"), fileLabels));
        Node blank = NodeFactory.createBlankNode("b1");
        assertEquals("_:b1", TurtleDocument.nodeText(blank, fileLabels));
        // D199: a blank node whose label is not written in the file is anonymous: [].
        Node anonymous = NodeFactory.createBlankNode("generated123");
        assertEquals("[]", TurtleDocument.nodeText(anonymous, fileLabels));
        Node literal = NodeFactory.createLiteralString("hello");
        assertEquals("\"hello\"", TurtleDocument.nodeText(literal, fileLabels));
    }

    @Test
    void parseKeepsFileBlankNodeLabelsAndMarksAnonymous() {
        String text = "@prefix ex: <http://example.com/> .\nex:s ex:p _:b0, [] .\n";
        TurtleDocument doc = TurtleDocument.parse(text.getBytes(StandardCharsets.UTF_8), "http://base.example/");
        assertFalse(doc.hasSyntaxError());
        assertEquals(2, doc.triples().size());
        Triple named = doc.triples().get(0);
        Triple anon = doc.triples().get(1);
        assertEquals("statement '<http://example.com/s> <http://example.com/p> _:b0'", doc.statementLocation(named));
        assertEquals("statement '<http://example.com/s> <http://example.com/p> []'", doc.statementLocation(anon));
    }

    @Test
    void literalTextPlainCarriesNoDatatype() {
        assertEquals("\"hello\"", TurtleDocument.literalText(NodeFactory.createLiteralString("hello")));
    }

    @Test
    void literalTextWithLanguage() {
        Node node = NodeFactory.createLiteralLang("hello", "en");
        assertEquals("\"hello\"@en", TurtleDocument.literalText(node));
    }

    @Test
    void literalTextWithDatatype() {
        Node node = NodeFactory.createLiteralDT("5", XSDDatatype.XSDinteger);
        assertEquals("\"5\"^^<http://www.w3.org/2001/XMLSchema#integer>", TurtleDocument.literalText(node));
    }

    @Test
    void literalTextEscapesSpecialCharacters() {
        Node node = NodeFactory.createLiteralString("a\"b\\c\nd\te\rf");
        assertEquals("\"a\\\"b\\\\c\\nd\\te\\rf\"", TurtleDocument.literalText(node));
    }

    @Test
    void statementLocationRendersTriple() {
        TurtleDocument doc = TurtleDocument.parse("".getBytes(StandardCharsets.UTF_8), "http://base.example/");
        Triple triple = Triple.create(
                NodeFactory.createURI("http://example.com/A"),
                NodeFactory.createURI("http://example.com/p"),
                NodeFactory.createLiteralString("v"));
        assertEquals("statement '<http://example.com/A> <http://example.com/p> \"v\"'", doc.statementLocation(triple));
    }

    @Test
    void relativePrefixResolvesUnderTheVersionUrlWithDirectoryBase() {
        // D57, D171: with the new version content URL as a directory base, './' resolves under
        // the version URL, so the reference is the vocabulary itself and is ignored (D12).
        TurtleDocument doc = TurtleDocument.parse(
                "@prefix ex: <./>. \nex:s ex:p ex:o .\n".getBytes(StandardCharsets.UTF_8),
                "http://base.example/content/N/versions/2/");
        assertFalse(doc.hasSyntaxError());
        assertEquals(
                "http://base.example/content/N/versions/2/",
                doc.prefixes().get(0).resolved());
    }

    @Test
    void resourceAndPrefixLocations() {
        // D65: the resource location wraps the IRI in angle brackets.
        assertEquals("resource '<http://example.com/A>'", TurtleDocument.resourceLocation("http://example.com/A"));
        TurtleDocument.PrefixDecl decl =
                new TurtleDocument.PrefixDecl("ex", "http://example.com/ns#", "http://example.com/ns#", 0);
        assertEquals("prefix 'ex' -> 'http://example.com/ns#'", TurtleDocument.prefixLocation(decl));
    }
}
