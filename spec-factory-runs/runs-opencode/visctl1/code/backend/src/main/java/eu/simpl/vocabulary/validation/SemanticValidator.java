package eu.simpl.vocabulary.validation;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.Problems;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.Triple;
import org.springframework.stereotype.Component;

/**
 * Semantic validation, rules S1 to S6 of D9. All rules run, all errors are returned in one
 * response, in file order within each rule. S7 (references) is checked by ReferenceChecker.
 */
@Component
public class SemanticValidator {

    private static final String RDF_TYPE = "http://www.w3.org/1999/02/22-rdf-syntax-ns#type";
    private static final String OWL_OBJECT_PROPERTY = "http://www.w3.org/2002/07/owl#ObjectProperty";
    private static final String OWL_DATATYPE_PROPERTY = "http://www.w3.org/2002/07/owl#DatatypeProperty";
    private static final String OWL_DISJOINT_WITH = "http://www.w3.org/2002/07/owl#disjointWith";
    private static final String SKOS_PREF_LABEL = "http://www.w3.org/2004/02/skos/core#prefLabel";

    public List<Issue> validate(TurtleSyntax.Parsed parsed) {
        List<Triple> triples = parsed.triples();
        Set<String> blankLabels = parsed.blankNodeLabels();
        List<Issue> issues = new ArrayList<>();

        Set<String> objectProperties = new LinkedHashSet<>();
        Set<String> datatypeProperties = new LinkedHashSet<>();
        Set<String> declarationOrder = new LinkedHashSet<>();
        Set<String> disjoint = new LinkedHashSet<>();
        for (Triple t : triples) {
            if (t.getPredicate().isURI() && RDF_TYPE.equals(t.getPredicate().getURI())
                    && t.getObject().isURI() && t.getSubject().isURI()) {
                if (OWL_OBJECT_PROPERTY.equals(t.getObject().getURI())) {
                    objectProperties.add(t.getSubject().getURI());
                    declarationOrder.add(t.getSubject().getURI());
                } else if (OWL_DATATYPE_PROPERTY.equals(t.getObject().getURI())) {
                    datatypeProperties.add(t.getSubject().getURI());
                    declarationOrder.add(t.getSubject().getURI());
                }
            }
            if (t.getPredicate().isURI() && OWL_DISJOINT_WITH.equals(t.getPredicate().getURI())
                    && t.getSubject().isURI() && t.getObject().isURI()) {
                disjoint.add(pair(t.getSubject().getURI(), t.getObject().getURI()));
            }
        }

        // S1: a literal is the object of a property declared owl:ObjectProperty.
        for (Triple t : triples) {
            if (t.getObject().isLiteral() && t.getPredicate().isURI()
                    && objectProperties.contains(t.getPredicate().getURI())) {
                issues.add(Problems.invalidInput("body", "vocabularyFile", "Literal value for object property",
                        Nodes.statement(t.getSubject(), t.getPredicate(), t.getObject(), blankLabels)));
            }
        }
        // S2: an IRI or blank node is the object of a property declared owl:DatatypeProperty.
        for (Triple t : triples) {
            if ((t.getObject().isURI() || t.getObject().isBlank()) && t.getPredicate().isURI()
                    && datatypeProperties.contains(t.getPredicate().getURI())) {
                issues.add(Problems.invalidInput("body", "vocabularyFile", "Resource value for datatype property",
                        Nodes.statement(t.getSubject(), t.getPredicate(), t.getObject(), blankLabels)));
            }
        }
        // S3: one IRI declared both owl:ObjectProperty and owl:DatatypeProperty (D144: one per property).
        for (String iri : declarationOrder) {
            if (objectProperties.contains(iri) && datatypeProperties.contains(iri)) {
                issues.add(Problems.invalidInput("body", "vocabularyFile",
                        "Property declared as both object and datatype property",
                        "resource '<" + iri + ">'"));
            }
        }
        // S4: two skos:prefLabel values with the same language tag on one subject (D53, D142).
        Map<String, Map<String, Integer>> labels = new LinkedHashMap<>();
        Map<String, Node> subjects = new LinkedHashMap<>();
        for (Triple t : triples) {
            if (t.getPredicate().isURI() && SKOS_PREF_LABEL.equals(t.getPredicate().getURI())
                    && t.getObject().isLiteral()) {
                String subjectKey = t.getSubject().toString();
                subjects.putIfAbsent(subjectKey, t.getSubject());
                String lang = t.getObject().getLiteralLanguage();
                lang = lang == null || lang.isEmpty() ? "none" : lang.toLowerCase(java.util.Locale.ROOT);
                labels.computeIfAbsent(subjectKey, k -> new LinkedHashMap<>()).merge(lang, 1, Integer::sum);
            }
        }
        for (Map.Entry<String, Map<String, Integer>> entry : labels.entrySet()) {
            for (Map.Entry<String, Integer> langEntry : entry.getValue().entrySet()) {
                if (langEntry.getValue() > 1) {
                    issues.add(Problems.invalidInput("body", "vocabularyFile",
                            "Duplicate preferred label for the same language",
                            "resource '" + Nodes.format(subjects.get(entry.getKey()), blankLabels)
                                    + "', language '" + langEntry.getKey() + "'"));
                }
            }
        }
        // S5: one resource typed with two classes the file declares owl:disjointWith (D143: one per resource).
        Map<String, List<String>> types = new LinkedHashMap<>();
        Map<String, Node> typedSubjects = new LinkedHashMap<>();
        for (Triple t : triples) {
            if (t.getPredicate().isURI() && RDF_TYPE.equals(t.getPredicate().getURI()) && t.getObject().isURI()) {
                String key = t.getSubject().toString();
                typedSubjects.putIfAbsent(key, t.getSubject());
                types.computeIfAbsent(key, k -> new ArrayList<>()).add(t.getObject().getURI());
            }
        }
        for (Map.Entry<String, List<String>> entry : types.entrySet()) {
            List<String> classes = entry.getValue();
            boolean found = false;
            for (int i = 0; i < classes.size() && !found; i++) {
                for (int j = i + 1; j < classes.size() && !found; j++) {
                    if (disjoint.contains(pair(classes.get(i), classes.get(j)))) {
                        found = true;
                    }
                }
            }
            if (found) {
                issues.add(Problems.invalidInput("body", "vocabularyFile",
                        "Resource is an instance of disjoint classes",
                        Nodes.resource(typedSubjects.get(entry.getKey()), blankLabels)));
            }
        }
        // S6: the file holds no triples.
        if (triples.isEmpty()) {
            issues.add(Problems.invalidInput("body", "vocabularyFile", "Vocabulary contains no statements",
                    "document"));
        }
        return issues;
    }

    private static String pair(String a, String b) {
        return a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
    }
}
