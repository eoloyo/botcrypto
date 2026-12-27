package eu.europa.ec.simpl.vocabularymanager.validation;

import java.util.List;

public final class ValidationModels {
    private ValidationModels() {}

    public record PrefixDeclaration(String prefix, String namespace, String rawNamespace) {}

    public record ParsedTurtle(
            List<org.apache.jena.graph.Triple> triples,
            org.apache.jena.rdf.model.Model model,
            List<PrefixDeclaration> prefixes,
            java.util.Set<String> explicitBlankNodes) {
        public boolean isEmpty() {
            return triples.isEmpty();
        }
    }

    public record ValidationError(String detail, String location) {}

    public record ValidationWarning(String code, String description, String location) {}

    public record ValidationOutcome(List<ValidationError> errors, List<ValidationWarning> warnings) {
        public boolean hasErrors() {
            return !errors.isEmpty();
        }
    }

    public record SyntaxResult(ParsedTurtle turtle, ValidationError syntaxError) {
        public boolean valid() {
            return syntaxError == null;
        }
    }
}
