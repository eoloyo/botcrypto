package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.Issue;
import be.simpl.vocabulary.Model.ReferenceTarget;
import be.simpl.vocabulary.Model.ValidationWarning;
import be.simpl.vocabulary.Model.VocabularyStatus;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.graph.Triple;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RiotException;
import org.apache.jena.riot.RiotParseException;
import org.apache.jena.riot.lang.LabelToNode;
import org.apache.jena.riot.system.ErrorHandlerFactory;
import org.apache.jena.riot.system.StreamRDF;
import org.apache.jena.riot.system.StreamRDFBase;
import org.apache.jena.riot.system.StreamRDFLib;
import org.apache.jena.riot.tokens.Token;
import org.apache.jena.riot.tokens.TokenType;
import org.apache.jena.riot.tokens.Tokenizer;
import org.apache.jena.riot.tokens.TokenizerText;
import org.apache.jena.vocabulary.OWL;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.SKOS;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ValidationService {
  private static final String OWL_NS = OWL.getURI();
  private static final String RDF_NS = RDF.getURI();
  private static final Set<String> W3C =
      Set.of(
          VocabularyStore.normalizeUri(RDF_NS),
          VocabularyStore.normalizeUri("http://www.w3.org/2000/01/rdf-schema#"),
          VocabularyStore.normalizeUri(OWL_NS),
          VocabularyStore.normalizeUri("http://www.w3.org/2001/XMLSchema#"),
          VocabularyStore.normalizeUri(SKOS.getURI()));

  private final VocabularyStore store;
  private final String contentBase;

  public ValidationService(
      VocabularyStore store,
      @Value("${vocabulary.content-base-url:https://authority.example/vocabulary-manager}")
          String contentBase) {
    this.store = store;
    this.contentBase = contentBase.replaceAll("/+$", "");
  }

  public record PrefixDeclaration(String prefix, String namespace, String resolvedNamespace) {}

  public record ParsedContent(
      Model model, List<Triple> triples, List<PrefixDeclaration> prefixes) {}

  private static final class PreservingLabelToNode extends LabelToNode {
    private final LabelToNode delegate = LabelToNode.createUseLabelAsGiven();
    private long anonymous;

    private PreservingLabelToNode() {
      super(null, null);
    }

    @Override
    public Node get(Node scope, String label) {
      return label == null ? create() : delegate.get(scope, label);
    }

    @Override
    public Node create() {
      return NodeFactory.createBlankNode("vm-anonymous-" + anonymous++);
    }

    @Override
    public void clear() {
      delegate.clear();
    }
  }

  public List<ValidationWarning> validateInternal(
      byte[] bytes, String baseIri, String currentVocabularyName) {
    ParsedContent parsed = parse(bytes, baseIri);
    if (parsed.model().isEmpty()) {
      throw Problems.validation(
          List.of(Issue.validation("Vocabulary contains no statements", "document")), false);
    }
    List<Issue> issues = semanticIssues(parsed.triples());
    ReferenceResult references = references(parsed, currentVocabularyName);
    issues.addAll(references.issues());
    if (!issues.isEmpty()) {
      boolean truncated = issues.size() > 1000;
      throw Problems.validation(issues.subList(0, Math.min(1000, issues.size())), truncated);
    }
    return references.warnings();
  }

  public void validateExternal(byte[] bytes, String baseIri) {
    ParsedContent parsed = parse(bytes, baseIri);
    if (parsed.model().isEmpty()) {
      throw Problems.validation(
          List.of(Issue.validation("Vocabulary contains no statements", "document")), false);
    }
  }

  public ParsedContent parse(byte[] bytes, String baseIri) {
    try {
      StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(bytes));
    } catch (CharacterCodingException exception) {
      throw syntax("Encountered invalid Turtle syntax: content is not UTF-8", 1, 1);
    }
    Model model = ModelFactory.createDefaultModel();
    List<Triple> triples = new ArrayList<>();
    StreamRDF destination = StreamRDFLib.graph(model.getGraph());
    StreamRDF recording =
        new StreamRDFBase() {
          @Override
          public void start() {
            destination.start();
          }

          @Override
          public void triple(Triple triple) {
            triples.add(triple);
            destination.triple(triple);
          }

          @Override
          public void prefix(String prefix, String iri) {
            destination.prefix(prefix, iri);
          }

          @Override
          public void base(String base) {
            destination.base(base);
          }

          @Override
          public void finish() {
            destination.finish();
          }
        };
    try {
      RDFParser.create()
          .source(new ByteArrayInputStream(bytes))
          .lang(Lang.TURTLE)
          .base(baseIri)
          .strict(true)
          .labelToNode(new PreservingLabelToNode())
          .errorHandler(ErrorHandlerFactory.errorHandlerStrictSilent())
          .parse(recording);
      return new ParsedContent(model, List.copyOf(triples), declaredPrefixes(bytes, baseIri));
    } catch (RiotParseException exception) {
      throw syntax(
          "Encountered invalid Turtle syntax: " + exception.getOriginalMessage(),
          exception.getLine(),
          exception.getCol());
    } catch (RiotException exception) {
      throw syntax("Encountered invalid Turtle syntax: " + exception.getMessage(), 1, -1);
    }
  }

  private static List<PrefixDeclaration> declaredPrefixes(byte[] bytes, String baseIri) {
    List<PrefixDeclaration> prefixes = new ArrayList<>();
    String currentBase = baseIri;
    String directive = null;
    String prefix = null;
    Tokenizer tokenizer =
        TokenizerText.create()
            .source(new ByteArrayInputStream(bytes))
            .errorHandler(ErrorHandlerFactory.errorHandlerStrictSilent())
            .build();
    try {
      while (tokenizer.hasNext()) {
        Token token = tokenizer.next();
        if (directive == null) {
          if (token.getType() == TokenType.DIRECTIVE
              && (token.getImage().equals("prefix") || token.getImage().equals("base"))) {
            directive = token.getImage();
          } else if (token.getType() == TokenType.KEYWORD
              && (token.getImage().equalsIgnoreCase("prefix")
                  || token.getImage().equalsIgnoreCase("base"))) {
            directive = token.getImage().toLowerCase();
          }
          continue;
        }
        if (directive.equals("base")) {
          if (token.isIRI()) {
            currentBase = resolve(currentBase, token.getImage());
            directive = null;
          }
          continue;
        }
        if (prefix == null && token.getType() == TokenType.PREFIXED_NAME) {
          prefix = token.getImage();
          continue;
        }
        if (prefix != null && token.isIRI()) {
          prefixes.add(
              new PrefixDeclaration(
                  prefix, token.getImage(), resolve(currentBase, token.getImage())));
          prefix = null;
          directive = null;
        }
      }
    } finally {
      tokenizer.close();
    }
    return prefixes;
  }

  private static Problems.ProblemException syntax(String detail, long line, long column) {
    String location = "line " + Math.max(1, line) + (column > 0 ? ", column " + column : "");
    return Problems.validation(List.of(Issue.validation(detail, location)), false);
  }

  private List<Issue> semanticIssues(List<Triple> triples) {
    List<Issue> issues = new ArrayList<>();
    Set<String> objectProperties = new LinkedHashSet<>();
    Set<String> datatypeProperties = new LinkedHashSet<>();
    for (Triple triple : triples) {
      if (triple.getPredicate().equals(RDF.type.asNode()) && triple.getObject().isURI()) {
        if (triple.getObject().getURI().equals(OWL.ObjectProperty.getURI())) {
          if (triple.getSubject().isURI()) {
            objectProperties.add(triple.getSubject().getURI());
          }
        } else if (triple.getObject().getURI().equals(OWL.DatatypeProperty.getURI())
            && triple.getSubject().isURI()) {
          datatypeProperties.add(triple.getSubject().getURI());
        }
      }
    }
    for (Triple triple : triples) {
      if (!triple.getPredicate().isURI()) {
        continue;
      }
      String predicate = triple.getPredicate().getURI();
      if (objectProperties.contains(predicate) && triple.getObject().isLiteral()) {
        issues.add(Issue.validation("Literal value for object property", statement(triple)));
      }
      if (datatypeProperties.contains(predicate)
          && (triple.getObject().isURI() || triple.getObject().isBlank())) {
        issues.add(Issue.validation("Resource value for datatype property", statement(triple)));
      }
    }
    for (String property : objectProperties) {
      if (datatypeProperties.contains(property)) {
        issues.add(
            Issue.validation(
                "Property declared as both object and datatype property", resource(property)));
      }
    }
    Map<String, List<Triple>> labels = new LinkedHashMap<>();
    for (Triple triple : triples) {
      if (triple
              .getPredicate()
              .equals(org.apache.jena.graph.NodeFactory.createURI(SKOS.getURI() + "prefLabel"))
          && triple.getObject().isLiteral()) {
        String language =
            triple.getObject().getLiteralLanguage() == null
                    || triple.getObject().getLiteralLanguage().isEmpty()
                ? "none"
                : triple.getObject().getLiteralLanguage().toLowerCase();
        labels
            .computeIfAbsent(
                node(triple.getSubject()) + "\u0000" + language, ignored -> new ArrayList<>())
            .add(triple);
      }
    }
    for (List<Triple> duplicates : labels.values()) {
      if (duplicates.size() > 1) {
        Triple first = duplicates.get(0);
        String language =
            first.getObject().getLiteralLanguage() == null
                    || first.getObject().getLiteralLanguage().isEmpty()
                ? "none"
                : first.getObject().getLiteralLanguage().toLowerCase();
        issues.add(
            Issue.validation(
                "Duplicate preferred label for the same language",
                resource(first.getSubject()) + ", language '" + language + "'"));
      }
    }
    issues.addAll(disjointIssues(triples));
    return issues;
  }

  private List<Issue> disjointIssues(List<Triple> triples) {
    Set<String> disjoint = new HashSet<>();
    for (Triple triple : triples) {
      if (triple
              .getPredicate()
              .equals(org.apache.jena.graph.NodeFactory.createURI(OWL.getURI() + "disjointWith"))
          && triple.getSubject().isURI()
          && triple.getObject().isURI()) {
        disjoint.add(pair(triple.getSubject().getURI(), triple.getObject().getURI()));
      }
    }
    Map<String, Set<String>> types = new LinkedHashMap<>();
    Map<String, Node> resources = new HashMap<>();
    for (Triple triple : triples) {
      if (triple.getPredicate().equals(RDF.type.asNode()) && triple.getObject().isURI()) {
        String subject = node(triple.getSubject());
        types
            .computeIfAbsent(subject, ignored -> new LinkedHashSet<>())
            .add(triple.getObject().getURI());
        resources.put(subject, triple.getSubject());
      }
    }
    List<Issue> issues = new ArrayList<>();
    for (Map.Entry<String, Set<String>> entry : types.entrySet()) {
      List<String> classes = List.copyOf(entry.getValue());
      boolean found = false;
      for (int i = 0; i < classes.size() && !found; i++) {
        for (int j = i + 1; j < classes.size() && !found; j++) {
          if (disjoint.contains(pair(classes.get(i), classes.get(j)))) {
            issues.add(
                Issue.validation(
                    "Resource is an instance of disjoint classes",
                    resource(resources.get(entry.getKey()))));
            found = true;
          }
        }
      }
    }
    return issues;
  }

  private static String pair(String first, String second) {
    return first.compareTo(second) < 0 ? first + "\u0000" + second : second + "\u0000" + first;
  }

  private static String statement(Triple triple) {
    return "statement '"
        + node(triple.getSubject())
        + " "
        + node(triple.getPredicate())
        + " "
        + node(triple.getObject())
        + "'";
  }

  private static String resource(Node node) {
    return "resource '" + node(node) + "'";
  }

  private static String resource(String iri) {
    return "resource '<" + iri + ">'";
  }

  private static String node(Node node) {
    if (node.isBlank()) {
      String label = node.getBlankNodeLabel();
      return label.startsWith("vm-anonymous-") ? "[]" : "_:" + label;
    }
    return org.apache.jena.riot.out.NodeFmtLib.strNT(node);
  }

  private record ReferenceResult(List<Issue> issues, List<ValidationWarning> warnings) {}

  private record Reference(
      String prefix,
      String declaredNamespace,
      String resolvedNamespace,
      boolean internal,
      String name,
      String version,
      String key) {}

  private ReferenceResult references(ParsedContent parsed, String currentVocabularyName) {
    Map<String, Reference> distinct = new LinkedHashMap<>();
    for (PrefixDeclaration declaration : parsed.prefixes()) {
      String resolved = declaration.resolvedNamespace();
      Reference reference = reference(declaration, resolved, currentVocabularyName);
      distinct.putIfAbsent(resolved, reference);
    }
    List<String> keys =
        distinct.values().stream()
            .map(Reference::key)
            .filter(java.util.Objects::nonNull)
            .distinct()
            .toList();
    Map<String, ReferenceTarget> targets = new HashMap<>();
    for (ReferenceTarget target : store.resolveReferences(keys)) {
      targets.put(target.key(), target);
    }
    List<Issue> issues = new ArrayList<>();
    List<ValidationWarning> warnings = new ArrayList<>();
    Set<String> subjectIris = new LinkedHashSet<>();
    for (Triple triple : parsed.triples()) {
      if (triple.getSubject().isURI()) {
        subjectIris.add(triple.getSubject().getURI());
      }
    }
    for (Reference reference : distinct.values()) {
      String location =
          "prefix '" + reference.prefix() + "' -> '" + reference.declaredNamespace() + "'";
      if (reference.internal()) {
        if (reference.name().equals(currentVocabularyName)) {
          continue;
        }
        ReferenceTarget target = targets.get(reference.key());
        if (target == null) {
          String detail =
              reference.version() == null
                  ? "Referenced internal vocabulary '" + reference.name() + "' does not exist."
                  : "Referenced internal vocabulary '"
                      + reference.name()
                      + "' version "
                      + reference.version()
                      + " does not exist.";
          issues.add(Issue.validation(detail, location));
        } else if (target.status() == VocabularyStatus.DEPRECATED
            || target.vocabularyStatus() == VocabularyStatus.DEPRECATED) {
          StringBuilder description =
              new StringBuilder(
                  "Referenced internal vocabulary '"
                      + target.name()
                      + "' version "
                      + target.version()
                      + " is deprecated.");
          if (target.vocabularyStatus() == VocabularyStatus.DEPRECATED) {
            description
                .append(" The vocabulary '")
                .append(target.name())
                .append("' is deprecated.");
          } else if (target.latestActiveVersion() != null
              && !target.latestActiveVersion().equals(target.version())) {
            description
                .append(" Use version ")
                .append(target.latestActiveVersion())
                .append(", the latest ACTIVE version.");
          }
          warnings.add(
              new ValidationWarning(
                  "deprecatedVocabularyReference", description.toString(), location));
        }
      } else {
        String normalized = VocabularyStore.normalizeUri(reference.resolvedNamespace());
        boolean own =
            subjectIris.stream()
                .anyMatch(subject -> subject.startsWith(reference.resolvedNamespace()));
        ReferenceTarget target = targets.get(reference.key());
        if (!own && !W3C.contains(normalized) && target == null) {
          warnings.add(
              new ValidationWarning(
                  "externalReferenceSkipped",
                  "Cannot resolve external namespace '"
                      + reference.declaredNamespace()
                      + "' because no cached external vocabulary is registered.",
                  location));
        }
      }
    }
    return new ReferenceResult(issues, warnings);
  }

  private Reference reference(
      PrefixDeclaration declaration, String resolved, String currentVocabularyName) {
    String root = contentBase + "/content/";
    if (!resolved.startsWith(root)) {
      return new Reference(
          declaration.prefix(),
          declaration.namespace(),
          resolved,
          false,
          null,
          null,
          "external:" + VocabularyStore.normalizeUri(resolved));
    }
    String remainder = resolved.substring(root.length());
    int end = firstDelimiter(remainder);
    String name = remainder.substring(0, end);
    if (!RequestValidation.validName(name)) {
      return new Reference(
          declaration.prefix(),
          declaration.namespace(),
          resolved,
          false,
          null,
          null,
          "external:" + VocabularyStore.normalizeUri(resolved));
    }
    String tail = remainder.substring(end);
    String version = null;
    if (tail.startsWith("/versions/")) {
      String rawVersion = tail.substring("/versions/".length());
      int versionEnd = firstDelimiter(rawVersion);
      version = rawVersion.substring(0, versionEnd);
      if (!RequestValidation.DIGITS.matcher(version).matches() || version.isEmpty()) {
        return new Reference(
            declaration.prefix(),
            declaration.namespace(),
            resolved,
            true,
            name,
            version,
            "missing:" + resolved);
      }
      try {
        long parsed = Long.parseLong(version);
        if (parsed < 1 || parsed > Integer.MAX_VALUE) {
          return new Reference(
              declaration.prefix(),
              declaration.namespace(),
              resolved,
              true,
              name,
              version,
              "missing:" + resolved);
        }
        version = Long.toString(parsed);
      } catch (NumberFormatException exception) {
        return new Reference(
            declaration.prefix(),
            declaration.namespace(),
            resolved,
            true,
            name,
            version,
            "missing:" + resolved);
      }
    }
    String key = version == null ? "internal:" + name : "internal:" + name + "/versions/" + version;
    return new Reference(
        declaration.prefix(), declaration.namespace(), resolved, true, name, version, key);
  }

  private static int firstDelimiter(String value) {
    int slash = value.indexOf('/');
    int hash = value.indexOf('#');
    if (slash < 0) {
      return hash < 0 ? value.length() : hash;
    }
    if (hash < 0) {
      return slash;
    }
    return Math.min(slash, hash);
  }

  private static String resolve(String baseIri, String namespace) {
    try {
      return URI.create(baseIri).resolve(namespace).toString();
    } catch (IllegalArgumentException exception) {
      return namespace;
    }
  }
}
