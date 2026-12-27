package eu.europa.ec.simpl.vocabularymanager.validation;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.store.ExternalRepository;
import eu.europa.ec.simpl.vocabularymanager.store.ReferenceRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.Triple;
import org.apache.jena.rdf.model.Model;
import org.springframework.stereotype.Service;

@Service
public class ValidationService {
    private static final String RDF_TYPE = "http://www.w3.org/1999/02/22-rdf-syntax-ns#type";
    private static final String OWL_OBJECT_PROPERTY = "http://www.w3.org/2002/07/owl#ObjectProperty";
    private static final String OWL_DATATYPE_PROPERTY = "http://www.w3.org/2002/07/owl#DatatypeProperty";
    private static final String OWL_DISJOINT_WITH = "http://www.w3.org/2002/07/owl#disjointWith";
    private static final String SKOS_PREF_LABEL = "http://www.w3.org/2004/02/skos/core#prefLabel";
    private static final String XSD_STRING = "http://www.w3.org/2001/XMLSchema#string";
    private static final Set<String> W3C_NAMESPACES = Set.of(
            "http://www.w3.org/1999/02/22-rdf-syntax-ns",
            "http://www.w3.org/2000/01/rdf-schema",
            "http://www.w3.org/2002/07/owl",
            "http://www.w3.org/2001/XMLSchema",
            "http://www.w3.org/2004/02/skos/core");
    private static final int MAX_ISSUES = 1000;

    private final TurtleParser turtleParser;
    private final ReferenceRepository referenceRepository;
    private final VocabularyManagerProperties properties;

    public ValidationService(
            TurtleParser turtleParser,
            ReferenceRepository referenceRepository,
            VocabularyManagerProperties properties) {
        this.turtleParser = turtleParser;
        this.referenceRepository = referenceRepository;
        this.properties = properties;
    }

    public ValidationModels.SyntaxResult parse(byte[] bytes, String baseIri) {
        return turtleParser.parse(bytes, baseIri);
    }

    public ValidationModels.ValidationOutcome validateExternal(byte[] bytes, String baseIri) {
        ValidationModels.SyntaxResult syntax = turtleParser.parse(bytes, baseIri);
        if (!syntax.valid()) {
            return new ValidationModels.ValidationOutcome(List.of(syntax.syntaxError()), List.of());
        }
        if (syntax.turtle().isEmpty()) {
            return new ValidationModels.ValidationOutcome(
                    List.of(new ValidationModels.ValidationError("Vocabulary contains no statements", "document")),
                    List.of());
        }
        return new ValidationModels.ValidationOutcome(List.of(), List.of());
    }

    public ValidationModels.ValidationOutcome validateInternal(byte[] bytes, String baseIri, String ownName) {
        ValidationModels.SyntaxResult syntax = turtleParser.parse(bytes, baseIri);
        if (!syntax.valid()) {
            return new ValidationModels.ValidationOutcome(List.of(syntax.syntaxError()), List.of());
        }
        ValidationModels.ParsedTurtle turtle = syntax.turtle();
        List<ValidationModels.ValidationError> errors = new ArrayList<>();
        Model model = turtle.model();
        List<InternalPrefixRef> internalRefs = new ArrayList<>();
        List<ExternalPrefixRef> externalRefs = new ArrayList<>();
        List<ReferenceRepository.InternalKey> lookupInternal = new ArrayList<>();
        Set<String> lookupExternal = new LinkedHashSet<>();

        Set<String> subjectIris = new LinkedHashSet<>();
        for (Triple triple : turtle.triples()) {
            if (triple.getSubject().isURI()) {
                subjectIris.add(triple.getSubject().getURI());
            }
        }

        Set<String> seenNamespaces = new LinkedHashSet<>();
        for (ValidationModels.PrefixDeclaration declaration : turtle.prefixes()) {
            String ns = declaration.namespace();
            if (ns == null || !seenNamespaces.add(ns)) continue;
            parseNamespace(
                    declaration, ownName, subjectIris, internalRefs, externalRefs, lookupInternal, lookupExternal);
        }

        ReferenceRepository.LookupResult lookup = null;
        if (!lookupInternal.isEmpty() || !lookupExternal.isEmpty()) {
            lookup = referenceRepository.lookup(
                    new ReferenceRepository.LookupRequest(lookupInternal, new ArrayList<>(lookupExternal)));
        }

        semanticErrors(turtle, errors);
        referenceErrorsAndWarnings(
                new ArrayList<>(internalRefs), new ArrayList<>(externalRefs), lookup, ownName, errors, null);

        List<ValidationModels.ValidationWarning> warnings = new ArrayList<>();
        referenceErrorsAndWarnings(
                new ArrayList<>(internalRefs), new ArrayList<>(externalRefs), lookup, ownName, null, warnings);
        return new ValidationModels.ValidationOutcome(errors, warnings);
    }

    public List<Map<String, Object>> errorIssues(List<ValidationModels.ValidationError> errors) {
        List<Map<String, Object>> issues = new ArrayList<>();
        int limit = Math.min(errors.size(), MAX_ISSUES);
        for (int i = 0; i < limit; i++) {
            ValidationModels.ValidationError error = errors.get(i);
            issues.add(eu.europa.ec.simpl.vocabularymanager.problem.ProblemException.issue(
                    eu.europa.ec.simpl.vocabularymanager.problem.ProblemException.INPUT_INVALID,
                    error.detail(),
                    "body",
                    "vocabularyFile",
                    error.location()));
        }
        return issues;
    }

    public boolean isTruncated(int errorCount) {
        return errorCount > MAX_ISSUES;
    }

    private void parseNamespace(
            ValidationModels.PrefixDeclaration declaration,
            String ownName,
            Set<String> subjectIris,
            List<InternalPrefixRef> internalRefs,
            List<ExternalPrefixRef> externalRefs,
            List<ReferenceRepository.InternalKey> lookupInternal,
            Set<String> lookupExternal) {
        String ns = declaration.namespace();
        String contentBase = properties.contentBaseUrl();
        String internalPrefix = contentBase + "/content/";
        if (ns.startsWith(internalPrefix)) {
            String rest = ns.substring(internalPrefix.length());
            int end = rest.length();
            for (int i = 0; i < rest.length(); i++) {
                char c = rest.charAt(i);
                if (c == '/' || c == '#' || c == '?') {
                    end = i;
                    break;
                }
            }
            String name = rest.substring(0, end);
            if (!isValidName(name)) {
                externalRefs.add(new ExternalPrefixRef(declaration, subjectIris));
                String key = ExternalRepository.normalizeKey(ns);
                lookupExternal.add(key);
                return;
            }
            String remainder = rest.substring(end);
            boolean hasVersion = false;
            String versionText = null;
            Integer versionNumber = null;
            boolean versionValid = true;
            if (remainder.startsWith("/versions/")) {
                hasVersion = true;
                versionText = remainder.substring("/versions/".length());
                if (versionText.endsWith("#") || versionText.endsWith("/")) {
                    versionText = versionText.substring(0, versionText.length() - 1);
                }
                Integer parsed = parsePositiveInt(versionText);
                if (parsed == null) {
                    versionValid = false;
                } else {
                    versionNumber = parsed;
                }
            }
            InternalPrefixRef ref =
                    new InternalPrefixRef(declaration, name, hasVersion, versionText, versionNumber, versionValid);
            internalRefs.add(ref);
            if (!ownName.equals(name) && versionValid) {
                lookupInternal.add(new ReferenceRepository.InternalKey(name, hasVersion ? versionNumber : null));
            }
        } else {
            externalRefs.add(new ExternalPrefixRef(declaration, subjectIris));
            boolean w3c = W3C_NAMESPACES.contains(ExternalRepository.normalizeKey(ns));
            boolean own = isOwnNamespace(ns, subjectIris);
            if (!w3c && !own) {
                lookupExternal.add(ExternalRepository.normalizeKey(ns));
            }
        }
    }

    private boolean isValidName(String name) {
        return name.length() >= 3 && name.length() <= 64 && name.matches("^[A-Z][a-zA-Z0-9]*$");
    }

    private Integer parsePositiveInt(String value) {
        if (value == null || value.isEmpty() || !value.matches("[0-9]+")) return null;
        try {
            java.math.BigInteger number = new java.math.BigInteger(value);
            if (number.compareTo(java.math.BigInteger.ONE) < 0
                    || number.compareTo(java.math.BigInteger.valueOf(Integer.MAX_VALUE)) > 0) {
                return null;
            }
            return number.intValue();
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean isOwnNamespace(String ns, Set<String> subjectIris) {
        for (String subject : subjectIris) {
            if (subject.startsWith(ns)) return true;
        }
        String normalized = ExternalRepository.normalizeKey(ns);
        if (!normalized.isEmpty() && normalized.length() > 8) {
            for (String subject : subjectIris) {
                if (subject.startsWith(normalized)) return true;
            }
        }
        return false;
    }

    private void semanticErrors(ValidationModels.ParsedTurtle turtle, List<ValidationModels.ValidationError> errors) {
        Model model = turtle.model();
        Set<String> objectProperties = new LinkedHashSet<>();
        Set<String> datatypeProperties = new LinkedHashSet<>();
        Set<String> disjointPairs = new LinkedHashSet<>();

        for (Triple triple : turtle.triples()) {
            if (RDF_TYPE.equals(predicateUri(triple)) && triple.getObject().isURI()) {
                String type = triple.getObject().getURI();
                if (OWL_OBJECT_PROPERTY.equals(type) && triple.getSubject().isURI()) {
                    objectProperties.add(triple.getSubject().getURI());
                }
                if (OWL_DATATYPE_PROPERTY.equals(type) && triple.getSubject().isURI()) {
                    datatypeProperties.add(triple.getSubject().getURI());
                }
            }
            if (OWL_DISJOINT_WITH.equals(predicateUri(triple))
                    && triple.getSubject().isURI()
                    && triple.getObject().isURI()) {
                disjointPairs.add(
                        pairKey(triple.getSubject().getURI(), triple.getObject().getURI()));
            }
        }

        for (Triple triple : turtle.triples()) {
            String predicate = predicateUri(triple);
            if (predicate == null) continue;
            if (objectProperties.contains(predicate) && triple.getObject().isLiteral()) {
                errors.add(new ValidationModels.ValidationError(
                        "Literal value for object property",
                        "statement '" + statement(triple, turtle.explicitBlankNodes()) + ">'"));
            }
            if (datatypeProperties.contains(predicate) && !triple.getObject().isLiteral()) {
                errors.add(new ValidationModels.ValidationError(
                        "Resource value for datatype property",
                        "statement '" + statement(triple, turtle.explicitBlankNodes()) + ">'"));
            }
        }

        Set<String> both = new LinkedHashSet<>(objectProperties);
        both.retainAll(datatypeProperties);
        for (String property : both) {
            errors.add(new ValidationModels.ValidationError(
                    "Property declared as both object and datatype property", "resource '<" + property + ">'"));
        }

        Map<String, Integer> labelGroups = new LinkedHashMap<>();
        Map<String, String> labelLocations = new LinkedHashMap<>();
        for (Triple triple : turtle.triples()) {
            if (!SKOS_PREF_LABEL.equals(predicateUri(triple))) continue;
            if (!triple.getObject().isLiteral()) continue;
            String subject = resourceName(triple.getSubject(), turtle.explicitBlankNodes());
            String language = triple.getObject().getLiteralLanguage();
            String tag = language == null || language.isBlank() ? "none" : language.toLowerCase(Locale.ROOT);
            String key = subject + "\u0000" + tag;
            labelGroups.merge(key, 1, Integer::sum);
            labelLocations.putIfAbsent(key, "resource '<" + subject + ">', language '" + tag + "'");
        }
        for (Map.Entry<String, Integer> entry : labelGroups.entrySet()) {
            if (entry.getValue() > 1) {
                errors.add(new ValidationModels.ValidationError(
                        "Duplicate preferred label for the same language", labelLocations.get(entry.getKey())));
            }
        }

        Map<String, Set<String>> typesByResource = new LinkedHashMap<>();
        for (Triple triple : turtle.triples()) {
            if (RDF_TYPE.equals(predicateUri(triple)) && triple.getObject().isURI()) {
                typesByResource
                        .computeIfAbsent(
                                resourceName(triple.getSubject(), turtle.explicitBlankNodes()),
                                k -> new LinkedHashSet<>())
                        .add(triple.getObject().getURI());
            }
        }
        for (Map.Entry<String, Set<String>> entry : typesByResource.entrySet()) {
            List<String> types = new ArrayList<>(entry.getValue());
            boolean disjoint = false;
            for (int i = 0; i < types.size() && !disjoint; i++) {
                for (int j = i + 1; j < types.size(); j++) {
                    if (disjointPairs.contains(pairKey(types.get(i), types.get(j)))) {
                        disjoint = true;
                        break;
                    }
                }
            }
            if (disjoint) {
                errors.add(new ValidationModels.ValidationError(
                        "Resource is an instance of disjoint classes", "resource '<" + entry.getKey() + ">'"));
            }
        }

        if (turtle.isEmpty()) {
            errors.add(new ValidationModels.ValidationError("Vocabulary contains no statements", "document"));
        }
    }

    private void referenceErrorsAndWarnings(
            List<InternalPrefixRef> internalRefs,
            List<ExternalPrefixRef> externalRefs,
            ReferenceRepository.LookupResult lookup,
            String ownName,
            List<ValidationModels.ValidationError> errors,
            List<ValidationModels.ValidationWarning> warnings) {
        for (InternalPrefixRef ref : internalRefs) {
            if (ownName.equals(ref.name())) continue;
            String location = location(ref.declaration());
            if (!ref.versionValid()) {
                if (errors != null) {
                    errors.add(new ValidationModels.ValidationError(
                            "Referenced internal vocabulary '"
                                    + ref.name()
                                    + "' version "
                                    + ref.versionText()
                                    + " does not exist.",
                            location));
                }
                continue;
            }
            ReferenceRepository.InternalKey key =
                    new ReferenceRepository.InternalKey(ref.name(), ref.hasVersion() ? ref.versionNumber() : null);
            ReferenceRepository.InternalRefInfo info = lookup == null || lookup.internal() == null
                    ? null
                    : lookup.internal().get(key);
            if (info == null || !info.exists()) {
                if (errors != null) {
                    String detail = ref.hasVersion()
                            ? "Referenced internal vocabulary '"
                                    + ref.name()
                                    + "' version "
                                    + ref.versionNumber()
                                    + " does not exist."
                            : "Referenced internal vocabulary '" + ref.name() + "' does not exist.";
                    errors.add(new ValidationModels.ValidationError(detail, location));
                }
                continue;
            }
            if (ref.hasVersion() && info.requestedVersionStatus() == null) {
                if (errors != null) {
                    errors.add(new ValidationModels.ValidationError(
                            "Referenced internal vocabulary '"
                                    + ref.name()
                                    + "' version "
                                    + ref.versionNumber()
                                    + " does not exist.",
                            location));
                }
                continue;
            }
            int referencedVersion = ref.hasVersion() ? ref.versionNumber() : info.latestVersion();
            String versionStatus = ref.hasVersion() ? info.requestedVersionStatus() : info.latestVersionStatus();
            boolean effectivelyDeprecated =
                    "DEPRECATED".equals(versionStatus) || "DEPRECATED".equals(info.vocabStatus());
            if (effectivelyDeprecated && warnings != null) {
                StringBuilder description = new StringBuilder("Referenced internal vocabulary '"
                        + ref.name()
                        + "' version "
                        + referencedVersion
                        + " is deprecated.");
                if ("ACTIVE".equals(info.vocabStatus())) {
                    Integer latestActive = info.latestActiveVersion();
                    if (latestActive != null && latestActive != referencedVersion) {
                        description.append(" Use version ").append(latestActive).append(", the latest ACTIVE version.");
                    }
                } else if ("DEPRECATED".equals(info.vocabStatus())) {
                    description.append(" The vocabulary '").append(ref.name()).append("' is deprecated.");
                }
                warnings.add(new ValidationModels.ValidationWarning(
                        "deprecatedVocabularyReference", description.toString(), location));
            }
        }
        for (ExternalPrefixRef ref : externalRefs) {
            String ns = ref.declaration().namespace();
            String normalized = ExternalRepository.normalizeKey(ns);
            if (W3C_NAMESPACES.contains(normalized)) continue;
            if (isOwnNamespace(ns, ref.subjectIris())) continue;
            boolean registered = lookup != null
                    && lookup.externalRegistered() != null
                    && lookup.externalRegistered().contains(normalized);
            if (!registered && warnings != null) {
                warnings.add(new ValidationModels.ValidationWarning(
                        "externalReferenceSkipped",
                        "Cannot resolve external namespace '"
                                + ref.declaration().rawNamespace()
                                + "' because no cached external vocabulary is registered.",
                        location(ref.declaration())));
            }
        }
    }

    private String location(ValidationModels.PrefixDeclaration declaration) {
        return "prefix '" + declaration.prefix() + "' -> '" + declaration.rawNamespace() + "'";
    }

    private String predicateUri(Triple triple) {
        return triple.getPredicate().isURI() ? triple.getPredicate().getURI() : null;
    }

    private String pairKey(String first, String second) {
        return first.compareTo(second) <= 0 ? first + "\u0000" + second : second + "\u0000" + first;
    }

    private String statement(Triple triple, Set<String> explicitBlankNodes) {
        return ntriplesNode(triple.getSubject(), explicitBlankNodes)
                + " "
                + ntriplesNode(triple.getPredicate(), explicitBlankNodes)
                + " "
                + ntriplesNode(triple.getObject(), explicitBlankNodes);
    }

    private String ntriplesNode(Node node, Set<String> explicitBlankNodes) {
        if (node.isURI()) return "<" + node.getURI() + ">";
        if (node.isBlank()) {
            String label = node.getBlankNodeLabel();
            return explicitBlankNodes.contains(label) ? "_:" + label : "[]";
        }
        if (node.isLiteral()) {
            StringBuilder builder = new StringBuilder();
            builder.append('"').append(escape(node.getLiteralLexicalForm())).append('"');
            String lang = node.getLiteralLanguage();
            if (lang != null && !lang.isBlank()) {
                builder.append('@').append(lang);
            } else {
                String datatype = node.getLiteralDatatypeURI();
                if (datatype != null && !XSD_STRING.equals(datatype)) {
                    builder.append("^^<").append(datatype).append('>');
                }
            }
            return builder.toString();
        }
        return node.toString();
    }

    private String resourceName(Node node, Set<String> explicitBlankNodes) {
        if (node.isURI()) return node.getURI();
        if (node.isBlank()) {
            String label = node.getBlankNodeLabel();
            return explicitBlankNodes.contains(label) ? "_:" + label : "[]";
        }
        return ntriplesNode(node, explicitBlankNodes);
    }

    private String escape(String value) {
        if (value == null) return "";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> builder.append("\\\\");
                case '"' -> builder.append("\\\"");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> builder.append(c);
            }
        }
        return builder.toString();
    }

    private record InternalPrefixRef(
            ValidationModels.PrefixDeclaration declaration,
            String name,
            boolean hasVersion,
            String versionText,
            Integer versionNumber,
            boolean versionValid) {}

    private record ExternalPrefixRef(ValidationModels.PrefixDeclaration declaration, Set<String> subjectIris) {}
}
