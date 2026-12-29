package eu.simpl.vocabulary.validation;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabulary.problem.Issue;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * D199: a blank node is written as _:label with the label from the file; an anonymous blank node
 * ([ ] or a collection) is written as []. These tests run the real Turtle parser and the real
 * semantic validator together, so the label scan, the parser profile and the location writer are
 * tested as one path.
 */
class BlankNodeLocationTest {

    private static final String HEAD = "@prefix ex: <http://example.org/> .\n"
            + "@prefix owl: <http://www.w3.org/2002/07/owl#> .\n"
            + "ex:p a owl:DatatypeProperty .\n";

    private final TurtleSyntax syntax = new TurtleSyntax();
    private final SemanticValidator validator = new SemanticValidator();

    private List<Issue> validate(String turtle) {
        TurtleSyntax.Parsed parsed = syntax.parse(turtle.getBytes(StandardCharsets.UTF_8), "http://example.org/");
        return validator.validate(parsed);
    }

    @Test
    void anonymousBlankNodeIsWrittenAsEmptyBrackets() {
        List<Issue> issues = validate(HEAD + "ex:s ex:p [] .\n");
        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).location())
                .isEqualTo("statement '<http://example.org/s> <http://example.org/p> []'");
    }

    @Test
    void namedBlankNodeIsWrittenWithItsLabelFromTheFile() {
        List<Issue> issues = validate(HEAD + "ex:s ex:p _:b0 .\n");
        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).location())
                .isEqualTo("statement '<http://example.org/s> <http://example.org/p> _:b0'");
    }

    @Test
    void bracketBlankNodeIsWrittenAsEmptyBrackets() {
        List<Issue> issues = validate(HEAD + "ex:s ex:p [ ex:q \"v\" ] .\n");
        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).location())
                .isEqualTo("statement '<http://example.org/s> <http://example.org/p> []'");
    }

    @Test
    void collectionBlankNodeIsWrittenAsEmptyBrackets() {
        List<Issue> issues = validate(HEAD + "ex:s ex:p (ex:a ex:b) .\n");
        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).location())
                .isEqualTo("statement '<http://example.org/s> <http://example.org/p> []'");
    }

    @Test
    void twoReferencesToOneLabelKeepTheSameNode() {
        // The label from the file identifies one blank node across the whole file.
        TurtleSyntax.Parsed parsed = syntax.parse(
                (HEAD + "ex:s ex:p _:b0 .\nex:s2 ex:p _:b0 .\n").getBytes(StandardCharsets.UTF_8),
                "http://example.org/");
        assertThat(parsed.blankNodeLabels()).containsExactly("b0");
        List<Issue> issues = validator.validate(parsed);
        assertThat(issues).hasSize(2);
        assertThat(issues.get(0).location()).endsWith("_:b0'");
        assertThat(issues.get(1).location()).endsWith("_:b0'");
        // triples: the property declaration, then the two statements with _:b0
        assertThat(parsed.triples().get(1).getObject()).isEqualTo(parsed.triples().get(2).getObject());
    }

    @Test
    void distinctLabelsStayDistinctNodes() {
        TurtleSyntax.Parsed parsed = syntax.parse(
                (HEAD + "ex:s ex:p _:b0 .\nex:s ex:p _:b1 .\n").getBytes(StandardCharsets.UTF_8),
                "http://example.org/");
        assertThat(parsed.triples().get(1).getObject()).isNotEqualTo(parsed.triples().get(2).getObject());
    }
}
