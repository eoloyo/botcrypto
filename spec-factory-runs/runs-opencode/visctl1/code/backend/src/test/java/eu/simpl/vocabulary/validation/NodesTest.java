package eu.simpl.vocabulary.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.junit.jupiter.api.Test;

class NodesTest {

    @Test
    void formatsAnUriInAngleBrackets() {
        assertThat(Nodes.format(NodeFactory.createURI("http://ex/s"))).isEqualTo("<http://ex/s>");
    }

    @Test
    void formatsABlankNodeWithItsLabel() {
        assertThat(Nodes.format(NodeFactory.createBlankNode("b1"))).isEqualTo("_:b1");
    }

    @Test
    void formatsAPlainLiteralQuoted() {
        assertThat(Nodes.format(NodeFactory.createLiteralString("v"))).isEqualTo("\"v\"");
    }

    @Test
    void formatsALiteralWithALanguageTag() {
        assertThat(Nodes.format(NodeFactory.createLiteralLang("v", "en"))).isEqualTo("\"v\"@en");
    }

    @Test
    void formatsALiteralWithADatatype() {
        Node node = NodeFactory.createLiteralDT("42", XSDDatatype.XSDinteger);
        assertThat(Nodes.format(node))
                .isEqualTo("\"42\"^^<http://www.w3.org/2001/XMLSchema#integer>");
    }

    @Test
    void omitsTheXsdStringDatatype() {
        Node node = NodeFactory.createLiteralDT("v", XSDDatatype.XSDstring);
        assertThat(Nodes.format(node)).isEqualTo("\"v\"");
    }

    @Test
    void escapesSpecialCharactersInTheLexicalForm() {
        Node node = NodeFactory.createLiteralString("a\\b\"c\nd\re\tf");
        assertThat(Nodes.format(node)).isEqualTo("\"a\\\\b\\\"c\\nd\\re\\tf\"");
    }

    @Test
    void literalRejectsNonLiteralNodes() {
        assertThatThrownBy(() -> Nodes.literal(NodeFactory.createURI("http://ex/s")))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void statementCombinesTheThreeNodes() {
        String statement = Nodes.statement(
                NodeFactory.createURI("http://ex/s"),
                NodeFactory.createURI("http://ex/p"),
                NodeFactory.createLiteralLang("v", "en"));

        assertThat(statement).isEqualTo("statement '<http://ex/s> <http://ex/p> \"v\"@en'");
    }

    @Test
    void resourceWrapsTheFormattedNode() {
        assertThat(Nodes.resource(NodeFactory.createURI("http://ex/r")))
                .isEqualTo("resource '<http://ex/r>'");
        assertThat(Nodes.resource(NodeFactory.createBlankNode("b1"))).isEqualTo("resource '_:b1'");
    }
}
