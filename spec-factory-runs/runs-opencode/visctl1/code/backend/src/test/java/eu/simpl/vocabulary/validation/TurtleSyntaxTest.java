package eu.simpl.vocabulary.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.jena.graph.Triple;
import org.junit.jupiter.api.Test;

class TurtleSyntaxTest {

    private static final String BASE =
            "https://authority.example/vocabulary-manager/content/MyVocab/versions/1";

    private final TurtleSyntax syntax = new TurtleSyntax();

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void parsesValidTurtleAndCollectsTriplesInFileOrder() {
        TurtleSyntax.Parsed parsed = syntax.parse(utf8(
                "@prefix ex: <http://example.org/> .\n"
                        + "ex:s ex:p ex:o .\n"
                        + "ex:s2 ex:p \"literal\" .\n"), BASE);

        assertThat(parsed.triples()).hasSize(2);
        Triple first = parsed.triples().get(0);
        assertThat(first.getSubject().getURI()).isEqualTo("http://example.org/s");
        assertThat(first.getPredicate().getURI()).isEqualTo("http://example.org/p");
        assertThat(first.getObject().getURI()).isEqualTo("http://example.org/o");
        Triple second = parsed.triples().get(1);
        assertThat(second.getObject().isLiteral()).isTrue();
        assertThat(second.getObject().getLiteralLexicalForm()).isEqualTo("literal");
    }

    @Test
    void resolvesRelativeIrisAgainstTheBaseIri() {
        TurtleSyntax.Parsed parsed = syntax.parse(utf8(
                "@prefix ex: <http://example.org/> .\n<s> ex:p <o> .\n"), BASE);

        String baseDir = BASE.substring(0, BASE.length() - 1);
        Triple triple = parsed.triples().get(0);
        assertThat(triple.getSubject().getURI()).isEqualTo(baseDir + "s");
        assertThat(triple.getObject().getURI()).isEqualTo(baseDir + "o");
    }

    @Test
    void scansAtPrefixAndSparqlPrefixDeclarationsInFileOrder() {
        TurtleSyntax.Parsed parsed = syntax.parse(utf8(
                "@prefix b: <http://b/> .\n"
                        + "PREFIX a: <http://a/>\n"
                        + "@prefix c: <http://c/> .\n"
                        + "b:s a:p c:o .\n"), BASE);

        assertThat(parsed.prefixes()).containsExactly(
                new TurtleSyntax.PrefixDecl("b", "http://b/"),
                new TurtleSyntax.PrefixDecl("a", "http://a/"),
                new TurtleSyntax.PrefixDecl("c", "http://c/"));
    }

    @Test
    void scansTheDefaultPrefixWithAnEmptyName() {
        TurtleSyntax.Parsed parsed = syntax.parse(utf8(
                "@prefix : <http://example.org/> .\n:s :p :o .\n"), BASE);

        assertThat(parsed.prefixes())
                .containsExactly(new TurtleSyntax.PrefixDecl("", "http://example.org/"));
    }

    @Test
    void scansTheSparqlDefaultPrefixWithAnEmptyName() {
        List<TurtleSyntax.PrefixDecl> decls = TurtleSyntax.scanPrefixes(
                "PREFIX : <http://example.org/>\n:s :p :o .\n");

        assertThat(decls).containsExactly(new TurtleSyntax.PrefixDecl("", "http://example.org/"));
    }

    @Test
    void scanPrefixesIsCaseInsensitiveAndAllowsIndentation() {
        List<TurtleSyntax.PrefixDecl> decls = TurtleSyntax.scanPrefixes(
                "  @PREFIX Ex: <http://ex/> .\n\tprefix other: <http://other/>\n");

        assertThat(decls).containsExactly(
                new TurtleSyntax.PrefixDecl("Ex", "http://ex/"),
                new TurtleSyntax.PrefixDecl("other", "http://other/"));
    }

    @Test
    void scanPrefixesIgnoresPrefixLikeTextThatIsNotALineStartDeclaration() {
        List<TurtleSyntax.PrefixDecl> decls = TurtleSyntax.scanPrefixes(
                "ex:s ex:p \"@prefix fake: <http://fake/>\" .\n");

        assertThat(decls).isEmpty();
    }

    @Test
    void scanPrefixesKeepsDuplicateNamespaceDeclarations() {
        List<TurtleSyntax.PrefixDecl> decls = TurtleSyntax.scanPrefixes(
                "@prefix x: <http://same/> .\n@prefix y: <http://same/> .\n");

        assertThat(decls).containsExactly(
                new TurtleSyntax.PrefixDecl("x", "http://same/"),
                new TurtleSyntax.PrefixDecl("y", "http://same/"));
    }

    @Test
    void reportsLineAndColumnOfASyntaxError() {
        assertThatThrownBy(() -> syntax.parse(utf8(
                "@prefix ex: <http://example.org/> .\nex:s ex:p .\n"), BASE))
                .isInstanceOfSatisfying(TurtleSyntax.SyntaxError.class, e -> {
                    assertThat(e.line()).isEqualTo(2);
                    assertThat(e.column()).isEqualTo(11L);
                    assertThat(e.getMessage()).contains("Unrecognized");
                });
    }

    @Test
    void reportsTheLineOfAnUnterminatedTriple() {
        assertThatThrownBy(() -> syntax.parse(utf8(
                "@prefix ex: <http://example.org/> .\n\nex:s ex:p ex:o\nex:bad\n"), BASE))
                .isInstanceOfSatisfying(TurtleSyntax.SyntaxError.class, e -> {
                    assertThat(e.line()).isEqualTo(4);
                    assertThat(e.column()).isEqualTo(1L);
                    assertThat(e.getMessage()).contains("Triples not terminated by DOT");
                });
    }

    @Test
    void reportsABadCharacterInAnIri() {
        assertThatThrownBy(() -> syntax.parse(utf8(
                "@prefix ex: <http://exa mple.org/> .\nex:s ex:p ex:o .\n"), BASE))
                .isInstanceOfSatisfying(TurtleSyntax.SyntaxError.class, e -> {
                    assertThat(e.line()).isEqualTo(1);
                    assertThat(e.column()).isEqualTo(25L);
                    assertThat(e.getMessage()).contains("Bad character in IRI");
                });
    }

    @Test
    void emptyContentParsesToNoTriplesAndNoPrefixes() {
        TurtleSyntax.Parsed parsed = syntax.parse(utf8(""), BASE);

        assertThat(parsed.triples()).isEmpty();
        assertThat(parsed.prefixes()).isEmpty();
    }

    @Test
    void contentWithOnlyPrefixDeclarationsParsesToNoTriples() {
        TurtleSyntax.Parsed parsed = syntax.parse(utf8("@prefix ex: <http://example.org/> .\n"), BASE);

        assertThat(parsed.triples()).isEmpty();
        assertThat(parsed.prefixes()).hasSize(1);
    }

    @Test
    void commentOnlyContentParsesToNoTriples() {
        TurtleSyntax.Parsed parsed = syntax.parse(utf8("# just a comment\n"), BASE);

        assertThat(parsed.triples()).isEmpty();
    }

    @Test
    void finalTripleWithoutDotIsAcceptedByRiot() {
        // Jena RIOT accepts a final triple without the terminating dot.
        TurtleSyntax.Parsed parsed = syntax.parse(utf8(
                "@prefix ex: <http://example.org/> .\nex:s ex:p ex:o"), BASE);

        assertThat(parsed.triples()).hasSize(1);
    }

    @Test
    void syntaxErrorIsUncheckedAndExposesLineAndNullableColumn() {
        TurtleSyntax.SyntaxError withColumn = new TurtleSyntax.SyntaxError(3, 7L, "msg");
        assertThat(withColumn).isInstanceOf(RuntimeException.class);
        assertThat(withColumn.line()).isEqualTo(3);
        assertThat(withColumn.column()).isEqualTo(7L);
        assertThat(withColumn.getMessage()).isEqualTo("msg");

        TurtleSyntax.SyntaxError withoutColumn = new TurtleSyntax.SyntaxError(3, null, "msg");
        assertThat(withoutColumn.line()).isEqualTo(3);
        assertThat(withoutColumn.column()).isNull();
    }
}
