package eu.simpl.vocabularymanager.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.jena.graph.Triple;

/**
 * The semantic step of content validation (D9): rules S1 to S6 run on the parsed file, all rules
 * run and all errors are returned in one response. S7 (references) is checked by the
 * ReferenceChecker. Positions follow file order: prefix declarations first, then triples.
 */
public final class ValidationEngine {

    static final String RDF_TYPE = "http://www.w3.org/1999/02/22-rdf-syntax-ns#type";
    static final String OWL = "http://www.w3.org/2002/07/owl#";
    static final String OWL_OBJECT_PROPERTY = OWL + "ObjectProperty";
    static final String OWL_DATATYPE_PROPERTY = OWL + "DatatypeProperty";
    static final String OWL_DISJOINT_WITH = OWL + "disjointWith";
    static final String SKOS_PREF_LABEL = "http://www.w3.org/2004/02/skos/core#prefLabel";

    private ValidationEngine() {}

    /**
     * Runs S1 to S6 on the document. The position base is the number of prefix declarations, so
     * prefix-based issues (S7, warnings) sort before triple-based ones, as in a typical file.
     */
    public static void checkSemantics(TurtleDocument doc, ValidationResult result) {
        List<Triple> triples = doc.triples();
        long base = doc.prefixes().size();

        // S6: the file holds no triples.
        if (triples.isEmpty()) {
            result.addIssue("Vocabulary contains no statements", "document", 0);
            return;
        }

        // Declarations in the file.
        Map<String, Long> objectProperties = new HashMap<>();
        Map<String, Long> datatypeProperties = new HashMap<>();
        Set<String> disjointPairs = new HashSet<>();
        for (int i = 0; i < triples.size(); i++) {
            Triple t = triples.get(i);
            if (t.getPredicate().isURI()
                    && t.getPredicate().getURI().equals(RDF_TYPE)
                    && t.getObject().isURI()) {
                String type = t.getObject().getURI();
                if (type.equals(OWL_OBJECT_PROPERTY) && t.getSubject().isURI()) {
                    objectProperties.putIfAbsent(t.getSubject().getURI(), base + i);
                } else if (type.equals(OWL_DATATYPE_PROPERTY) && t.getSubject().isURI()) {
                    datatypeProperties.putIfAbsent(t.getSubject().getURI(), base + i);
                }
            }
            if (t.getPredicate().isURI()
                    && t.getPredicate().getURI().equals(OWL_DISJOINT_WITH)
                    && t.getSubject().isURI()
                    && t.getObject().isURI()) {
                disjointPairs.add(t.getSubject().getURI() + "|" + t.getObject().getURI());
                disjointPairs.add(t.getObject().getURI() + "|" + t.getSubject().getURI());
            }
        }

        // S1 and S2, in file order.
        for (int i = 0; i < triples.size(); i++) {
            Triple t = triples.get(i);
            if (!t.getPredicate().isURI()) {
                continue;
            }
            String predicate = t.getPredicate().getURI();
            if (objectProperties.containsKey(predicate) && t.getObject().isLiteral()) {
                result.addIssue("Literal value for object property", doc.statementLocation(t), base + i);
            }
            if (datatypeProperties.containsKey(predicate)
                    && (t.getObject().isURI() || t.getObject().isBlank())) {
                result.addIssue("Resource value for datatype property", doc.statementLocation(t), base + i);
            }
        }

        // S3: one issue per property declared as both (D144).
        for (Map.Entry<String, Long> entry : objectProperties.entrySet()) {
            if (datatypeProperties.containsKey(entry.getKey())) {
                long position = Math.min(entry.getValue(), datatypeProperties.get(entry.getKey()));
                result.addIssue(
                        "Property declared as both object and datatype property",
                        TurtleDocument.resourceLocation(entry.getKey()),
                        position);
            }
        }

        // S4: two skos:prefLabel values with the same language on one subject (D53, D142).
        Map<String, Map<String, List<Long>>> labels = new LinkedHashMap<>();
        for (int i = 0; i < triples.size(); i++) {
            Triple t = triples.get(i);
            if (t.getPredicate().isURI()
                    && t.getPredicate().getURI().equals(SKOS_PREF_LABEL)
                    && t.getSubject().isURI()
                    && t.getObject().isLiteral()) {
                String language = t.getObject().getLiteralLanguage().isEmpty()
                        ? "none"
                        : t.getObject().getLiteralLanguage().toLowerCase();
                labels.computeIfAbsent(t.getSubject().getURI(), k -> new LinkedHashMap<>())
                        .computeIfAbsent(language, k -> new ArrayList<>())
                        .add(base + i);
            }
        }
        for (Map.Entry<String, Map<String, List<Long>>> subject : labels.entrySet()) {
            for (Map.Entry<String, List<Long>> byLanguage : subject.getValue().entrySet()) {
                if (byLanguage.getValue().size() >= 2) {
                    result.addIssue(
                            "Duplicate preferred label for the same language",
                            TurtleDocument.resourceLocation(subject.getKey())
                                    + ", language '"
                                    + byLanguage.getKey()
                                    + "'",
                            byLanguage.getValue().get(0));
                }
            }
        }

        // S5: one issue per resource typed with two disjoint classes (D143).
        Map<String, List<String>> typesBySubject = new LinkedHashMap<>();
        Map<String, Long> firstTypePosition = new HashMap<>();
        for (int i = 0; i < triples.size(); i++) {
            Triple t = triples.get(i);
            if (t.getPredicate().isURI()
                    && t.getPredicate().getURI().equals(RDF_TYPE)
                    && t.getSubject().isURI()
                    && t.getObject().isURI()) {
                typesBySubject
                        .computeIfAbsent(t.getSubject().getURI(), k -> new ArrayList<>())
                        .add(t.getObject().getURI());
                firstTypePosition.putIfAbsent(t.getSubject().getURI(), base + i);
            }
        }
        for (Map.Entry<String, List<String>> entry : typesBySubject.entrySet()) {
            Set<String> types = new HashSet<>(entry.getValue());
            boolean disjoint = false;
            for (String type : types) {
                for (String other : types) {
                    if (!type.equals(other) && disjointPairs.contains(type + "|" + other)) {
                        disjoint = true;
                        break;
                    }
                }
                if (disjoint) {
                    break;
                }
            }
            if (disjoint) {
                result.addIssue(
                        "Resource is an instance of disjoint classes",
                        TurtleDocument.resourceLocation(entry.getKey()),
                        firstTypePosition.get(entry.getKey()));
            }
        }
    }
}
