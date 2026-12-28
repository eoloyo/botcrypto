package eu.simpl.vocabularymanager.validation;

import java.util.List;
import java.util.Set;
import org.apache.jena.graph.Triple;
import org.apache.jena.rdf.model.Model;

public record ParsedTurtle(
    Model model,
    List<Triple> triples,
    List<PrefixDeclaration> prefixes,
    Set<String> explicitBlankNodeLabels) {}
