package eu.simpl.vocabularymanager.validation;

import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.api.ProblemFactory;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.Triple;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RiotParseException;
import org.apache.jena.riot.lang.LabelToNode;
import org.apache.jena.riot.system.ErrorHandler;
import org.apache.jena.riot.system.StreamRDFBase;
import org.apache.jena.riot.tokens.Token;
import org.apache.jena.riot.tokens.TokenType;
import org.apache.jena.riot.tokens.Tokenizer;
import org.apache.jena.riot.tokens.TokenizerText;
import org.apache.jena.vocabulary.RDF;

public class TurtleValidator {
  public static final String RDF_NS = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
  public static final String RDFS_NS = "http://www.w3.org/2000/01/rdf-schema#";
  public static final String OWL_NS = "http://www.w3.org/2002/07/owl#";
  public static final String XSD_NS = "http://www.w3.org/2001/XMLSchema#";
  public static final String SKOS_NS = "http://www.w3.org/2004/02/skos/core#";

  private static final Set<String> W3C_NORMALIZED =
      Set.of(
          UriValidator.normalizeKey(RDF_NS),
          UriValidator.normalizeKey(RDFS_NS),
          UriValidator.normalizeKey(OWL_NS),
          UriValidator.normalizeKey(XSD_NS),
          UriValidator.normalizeKey(SKOS_NS));

  private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Z][a-zA-Z0-9]*$");
  private static final int MAX_ISSUES = 1000;

  private final String contentBase;

  public TurtleValidator(String contentBase) {
    this.contentBase = contentBase;
  }

  public ParsedTurtle parse(byte[] bytes, String baseIri) throws TurtleSyntaxException {
    Model model = ModelFactory.createDefaultModel();
    List<Triple> ordered = new ArrayList<>();
    final long[] firstLine = {-1};
    final long[] firstCol = {-1};
    final String[] firstMessage = {null};
    ErrorHandler handler =
        new ErrorHandler() {
          @Override
          public void warning(String message, long line, long col) {
            // warnings are not errors
          }

          @Override
          public void error(String message, long line, long col) {
            capture(message, line, col);
          }

          @Override
          public void fatal(String message, long line, long col) {
            capture(message, line, col);
          }

          private void capture(String message, long line, long col) {
            if (firstMessage[0] == null) {
              firstMessage[0] = message;
              firstLine[0] = line;
              firstCol[0] = col;
            }
          }
        };
    try {
      RDFParser.create()
          .source(new ByteArrayInputStream(bytes))
          .lang(Lang.TURTLE)
          .base(baseIri)
          .labelToNode(LabelToNode.createUseLabelEncoded())
          .errorHandler(handler)
          .parse(
              new StreamRDFBase() {
                @Override
                public void triple(Triple triple) {
                  ordered.add(triple);
                  model.getGraph().add(triple);
                }
              });
    } catch (RiotParseException e) {
      long line = firstLine[0] >= 0 ? firstLine[0] : e.getLine();
      long col = firstCol[0] >= 0 ? firstCol[0] : e.getCol();
      String msg = firstMessage[0] != null ? firstMessage[0] : e.getMessage();
      throw new TurtleSyntaxException(msg, line, col);
    } catch (RuntimeException e) {
      long line = firstLine[0] >= 0 ? firstLine[0] : -1;
      long col = firstCol[0] >= 0 ? firstCol[0] : -1;
      String msg = firstMessage[0] != null ? firstMessage[0] : e.getMessage();
      throw new TurtleSyntaxException(msg, line, col);
    }
    if (firstMessage[0] != null) {
      throw new TurtleSyntaxException(firstMessage[0], firstLine[0], firstCol[0]);
    }
    TokenScan scan = scanTokens(bytes);
    return new ParsedTurtle(model, ordered, scan.prefixes(), scan.explicitBlankNodes());
  }

  private record TokenScan(List<PrefixDeclaration> prefixes, Set<String> explicitBlankNodes) {}

  private TokenScan scanTokens(byte[] bytes) {
    List<PrefixDeclaration> prefixes = new ArrayList<>();
    Set<String> explicitBlankNodes = new LinkedHashSet<>();
    String text = new String(bytes, StandardCharsets.UTF_8);
    try {
      Tokenizer tokenizer = TokenizerText.fromString(text);
      while (tokenizer.hasNext()) {
        Token token = tokenizer.next();
        if (token.getType() == TokenType.BNODE && token.getImage() != null) {
          explicitBlankNodes.add(token.getImage());
          continue;
        }
        boolean prefixDirective =
            (token.getType() == TokenType.DIRECTIVE
                    && token.getImage() != null
                    && token.getImage().equalsIgnoreCase("prefix"))
                || (token.getType() == TokenType.KEYWORD
                    && token.getImage() != null
                    && token.getImage().equalsIgnoreCase("prefix"));
        if (prefixDirective) {
          if (tokenizer.hasNext()) {
            Token pname = tokenizer.next();
            if (tokenizer.hasNext()) {
              Token iri = tokenizer.next();
              if (pname.getType() == TokenType.PREFIXED_NAME && iri.getType() == TokenType.IRI) {
                String prefix = pname.getImage() == null ? "" : pname.getImage();
                String ns = iri.getImage() == null ? "" : iri.getImage();
                prefixes.add(new PrefixDeclaration(prefix, ns));
              }
            }
          }
        }
      }
    } catch (RuntimeException ignored) {
      // A tokenizer failure is reported by the authoritative parser instead.
    }
    return new TokenScan(prefixes, explicitBlankNodes);
  }

  public Dtos.Issue syntaxIssue(TurtleSyntaxException e) {
    String location =
        e.line() >= 0 ? "line " + e.line() + ", column " + Math.max(e.column(), 0) : "document";
    String detail = "Encountered invalid Turtle syntax: " + e.getMessage();
    return ProblemFactory.invalidInputIssue("vocabularyFile", detail, location);
  }

  public List<Dtos.Issue> semanticStructureErrors(ParsedTurtle parsed, boolean externalMode) {
    List<Dtos.Issue> errors = new ArrayList<>();
    if (externalMode) {
      if (parsed.triples().isEmpty()) {
        errors.add(
            ProblemFactory.invalidInputIssue(
                "vocabularyFile", "Vocabulary contains no statements", "document"));
      }
      return errors;
    }
    Model model = parsed.model();
    Resource objectProperty = model.createResource(OWL_NS + "ObjectProperty");
    Resource datatypeProperty = model.createResource(OWL_NS + "DatatypeProperty");
    Set<Node> objectProps = new LinkedHashSet<>();
    Set<Node> datatypeProps = new LinkedHashSet<>();
    for (Triple t : parsed.triples()) {
      if (t.getPredicate().getURI().equals(RDF.type.getURI())) {
        if (t.getObject().equals(objectProperty.asNode())) {
          objectProps.add(t.getSubject());
        }
        if (t.getObject().equals(datatypeProperty.asNode())) {
          datatypeProps.add(t.getSubject());
        }
      }
    }
    // S3: one property declared as both.
    for (Node p : objectProps) {
      if (datatypeProps.contains(p)) {
        errors.add(
            ProblemFactory.invalidInputIssue(
                "vocabularyFile",
                "Property declared as both object and datatype property",
                "resource '" + resourceText(p, parsed.explicitBlankNodeLabels()) + "'"));
      }
    }
    // S1 and S2 in file order.
    for (Triple t : parsed.triples()) {
      Node predicate = t.getPredicate();
      Node object = t.getObject();
      if (objectProps.contains(predicate) && object.isLiteral()) {
        errors.add(
            ProblemFactory.invalidInputIssue(
                "vocabularyFile",
                "Literal value for object property",
                "statement '" + statementText(t, parsed.explicitBlankNodeLabels()) + "'"));
      }
      if (datatypeProps.contains(predicate) && !object.isLiteral()) {
        errors.add(
            ProblemFactory.invalidInputIssue(
                "vocabularyFile",
                "Resource value for datatype property",
                "statement '" + statementText(t, parsed.explicitBlankNodeLabels()) + "'"));
      }
    }
    // S4: duplicate preferred labels per subject and language.
    Map<Node, Map<String, Integer>> prefLabels = new LinkedHashMap<>();
    for (Triple t : parsed.triples()) {
      if (t.getPredicate().getURI().equals(SKOS_NS + "prefLabel") && t.getObject().isLiteral()) {
        String lang = t.getObject().getLiteralLanguage();
        String key = lang == null || lang.isBlank() ? "none" : lang.toLowerCase();
        prefLabels
            .computeIfAbsent(t.getSubject(), k -> new LinkedHashMap<>())
            .merge(key, 1, Integer::sum);
      }
    }
    for (Map.Entry<Node, Map<String, Integer>> subjectEntry : prefLabels.entrySet()) {
      for (Map.Entry<String, Integer> langEntry : subjectEntry.getValue().entrySet()) {
        if (langEntry.getValue() > 1) {
          errors.add(
              ProblemFactory.invalidInputIssue(
                  "vocabularyFile",
                  "Duplicate preferred label for the same language",
                  "resource '"
                      + resourceText(subjectEntry.getKey(), parsed.explicitBlankNodeLabels())
                      + "', language '"
                      + langEntry.getKey()
                      + "'"));
        }
      }
    }
    // S5: resource typed with disjoint classes declared in the file.
    Set<String> disjointPairs = new HashSet<>();
    for (Triple t : parsed.triples()) {
      if (t.getPredicate().getURI().equals(OWL_NS + "disjointWith")
          && t.getSubject().isURI()
          && t.getObject().isURI()) {
        disjointPairs.add(pairKey(t.getSubject().getURI(), t.getObject().getURI()));
        disjointPairs.add(pairKey(t.getObject().getURI(), t.getSubject().getURI()));
      }
    }
    Map<Node, Set<String>> types = new LinkedHashMap<>();
    for (Triple t : parsed.triples()) {
      if (t.getPredicate().getURI().equals(RDF.type.getURI()) && t.getObject().isURI()) {
        types
            .computeIfAbsent(t.getSubject(), k -> new LinkedHashSet<>())
            .add(t.getObject().getURI());
      }
    }
    for (Map.Entry<Node, Set<String>> entry : types.entrySet()) {
      List<String> list = new ArrayList<>(entry.getValue());
      boolean found = false;
      for (int i = 0; i < list.size() && !found; i++) {
        for (int j = i + 1; j < list.size(); j++) {
          if (disjointPairs.contains(pairKey(list.get(i), list.get(j)))) {
            found = true;
            break;
          }
        }
      }
      if (found) {
        errors.add(
            ProblemFactory.invalidInputIssue(
                "vocabularyFile",
                "Resource is an instance of disjoint classes",
                "resource '"
                    + resourceText(entry.getKey(), parsed.explicitBlankNodeLabels())
                    + "'"));
      }
    }
    // S6: no statements.
    if (parsed.triples().isEmpty()) {
      errors.add(
          ProblemFactory.invalidInputIssue(
              "vocabularyFile", "Vocabulary contains no statements", "document"));
    }
    return errors;
  }

  public ReferenceRequirements extractReferences(
      ParsedTurtle parsed, String baseIri, String selfName) {
    List<ReferenceRequirements.InternalReference> internal = new ArrayList<>();
    List<ReferenceRequirements.ExternalReference> external = new ArrayList<>();
    Set<String> externalLookup = new LinkedHashSet<>();
    Map<String, PrefixDeclaration> seen = new LinkedHashMap<>();
    Set<String> subjectIris = new HashSet<>();
    for (Triple t : parsed.triples()) {
      if (t.getSubject().isURI()) {
        subjectIris.add(t.getSubject().getURI());
      }
    }
    URI base = null;
    try {
      base = URI.create(baseIri);
    } catch (RuntimeException ignored) {
      base = null;
    }
    String selfPrefix = contentBase + "/content/" + selfName;
    String contentPrefix = contentBase + "/content/";
    for (PrefixDeclaration decl : parsed.prefixes()) {
      String resolved = resolve(base, decl.namespace());
      // D12: references to the vocabulary being created or versioned are ignored.
      if (isSelfNamespace(resolved, selfPrefix)) {
        continue;
      }
      String dedupeKey = resolved;
      if (seen.containsKey(dedupeKey)) {
        continue;
      }
      seen.put(dedupeKey, decl);
      // D12: vocabulary's own namespace (prefix of a subject IRI) is ignored.
      if (isOwnNamespace(resolved, subjectIris)) {
        continue;
      }
      if (resolved.startsWith(contentPrefix)) {
        String rest = resolved.substring(contentPrefix.length());
        int cut = firstIndexOf(rest, '/', '#');
        String name = cut < 0 ? rest : rest.substring(0, cut);
        if (!isValidInternalName(name)) {
          addExternal(external, externalLookup, resolved, decl);
          continue;
        }
        String after = cut < 0 ? "" : rest.substring(cut);
        if (after.startsWith("/versions/")) {
          String vpart = after.substring("/versions/".length());
          int end = firstIndexOf(vpart, '/', '#');
          String vtext = end < 0 ? vpart : vpart.substring(0, end);
          Integer parsedVersion = UriValidator.parsePositiveInt(vtext);
          if (parsedVersion == null) {
            internal.add(
                new ReferenceRequirements.InternalReference(name, null, vtext, true, decl));
          } else {
            internal.add(
                new ReferenceRequirements.InternalReference(
                    name, parsedVersion, vtext, false, decl));
          }
        } else {
          internal.add(new ReferenceRequirements.InternalReference(name, null, null, false, decl));
        }
      } else {
        addExternal(external, externalLookup, resolved, decl);
      }
    }
    return new ReferenceRequirements(
        List.copyOf(internal), List.copyOf(external), List.copyOf(externalLookup));
  }

  private void addExternal(
      List<ReferenceRequirements.ExternalReference> external,
      Set<String> externalLookup,
      String resolved,
      PrefixDeclaration decl) {
    String normalized = UriValidator.normalizeKey(resolved);
    if (W3C_NORMALIZED.contains(normalized)) {
      return;
    }
    if (externalLookup.add(normalized)) {
      external.add(new ReferenceRequirements.ExternalReference(normalized, decl));
    }
  }

  public ValidationOutcome evaluateReferences(
      ReferenceRequirements req, ReferenceData data, List<Dtos.Issue> baseErrors) {
    List<Dtos.Issue> errors = new ArrayList<>(baseErrors);
    List<Dtos.ValidationWarning> warnings = new ArrayList<>();
    for (ReferenceRequirements.InternalReference ref : req.internalReferences()) {
      if (ref.badVersion()) {
        errors.add(
            ProblemFactory.invalidInputIssue(
                "vocabularyFile",
                "Referenced internal vocabulary '"
                    + ref.name()
                    + "' version "
                    + ref.versionText()
                    + " does not exist.",
                prefixLocation(ref.declaration(), true)));
        continue;
      }
      ReferenceData.VocabInfo vocab = data.vocabularies().get(ref.name());
      if (vocab == null) {
        String detail =
            ref.version() == null
                ? "Referenced internal vocabulary '" + ref.name() + "' does not exist."
                : "Referenced internal vocabulary '"
                    + ref.name()
                    + "' version "
                    + ref.version()
                    + " does not exist.";
        errors.add(
            ProblemFactory.invalidInputIssue(
                "vocabularyFile", detail, prefixLocation(ref.declaration(), true)));
        continue;
      }
      int targetVersion;
      String versionStatus;
      int latestVersion = vocab.latestVersion();
      Integer latestActive = vocab.latestActiveVersion();
      String vocabStatus = vocab.vocabularyStatus();
      if (ref.version() == null) {
        targetVersion = latestVersion;
        versionStatus = vocab.latestVersionStatus();
      } else {
        ReferenceData.VersionInfo vi =
            data.versions().getOrDefault(ref.name(), Map.of()).get(ref.version());
        if (vi == null) {
          errors.add(
              ProblemFactory.invalidInputIssue(
                  "vocabularyFile",
                  "Referenced internal vocabulary '"
                      + ref.name()
                      + "' version "
                      + ref.version()
                      + " does not exist.",
                  prefixLocation(ref.declaration(), true)));
          continue;
        }
        targetVersion = vi.version();
        versionStatus = vi.versionStatus();
        vocabStatus = vi.vocabularyStatus();
        latestVersion = vi.latestVersion();
        latestActive = vi.latestActiveVersion();
      }
      boolean deprecated = "DEPRECATED".equals(versionStatus) || "DEPRECATED".equals(vocabStatus);
      if (deprecated) {
        StringBuilder desc =
            new StringBuilder(
                "Referenced internal vocabulary '"
                    + ref.name()
                    + "' version "
                    + targetVersion
                    + " is deprecated.");
        if ("DEPRECATED".equals(vocabStatus)) {
          desc.append(" The vocabulary '").append(ref.name()).append("' is deprecated.");
        } else if (latestActive != null && latestActive != targetVersion) {
          desc.append(" Use version ").append(latestActive).append(", the latest ACTIVE version.");
        }
        warnings.add(
            new Dtos.ValidationWarning(
                "deprecatedVocabularyReference",
                desc.toString(),
                prefixLocation(ref.declaration(), false)));
      }
    }
    for (ReferenceRequirements.ExternalReference ext : req.externalReferences()) {
      if (data.externalKeys().contains(ext.normalizedKey())) {
        continue;
      }
      warnings.add(
          new Dtos.ValidationWarning(
              "externalReferenceSkipped",
              "Cannot resolve external namespace '"
                  + ext.declaration().namespace()
                  + "' because no cached external vocabulary is registered.",
              prefixLocation(ext.declaration(), false)));
    }
    int total = errors.size();
    boolean truncated = total > MAX_ISSUES;
    if (truncated) {
      errors = new ArrayList<>(errors.subList(0, MAX_ISSUES));
    }
    return new ValidationOutcome(List.copyOf(errors), List.copyOf(warnings), truncated, total);
  }

  private String prefixLocation(PrefixDeclaration decl, boolean unused) {
    return "prefix '" + decl.prefix() + "' -> '" + decl.namespace() + "'";
  }

  private static String pairKey(String a, String b) {
    return a + "\u0000" + b;
  }

  private static int firstIndexOf(String s, char a, char b) {
    int i = -1;
    for (int k = 0; k < s.length(); k++) {
      char c = s.charAt(k);
      if (c == a || c == b) {
        i = k;
        break;
      }
    }
    return i;
  }

  private static boolean isValidInternalName(String name) {
    return name.length() >= 3 && name.length() <= 64 && NAME_PATTERN.matcher(name).matches();
  }

  private static boolean isSelfNamespace(String resolved, String selfPrefix) {
    if (!resolved.startsWith(selfPrefix)) {
      return false;
    }
    if (resolved.length() == selfPrefix.length()) {
      return true;
    }
    char c = resolved.charAt(selfPrefix.length());
    return c == '#' || c == '/';
  }

  private static boolean isOwnNamespace(String resolved, Set<String> subjectIris) {
    if (resolved.isEmpty()) {
      return false;
    }
    for (String iri : subjectIris) {
      if (iri.startsWith(resolved)) {
        return true;
      }
    }
    return false;
  }

  private static String resolve(URI base, String raw) {
    try {
      if (raw.chars().anyMatch(c -> c <= 0x20 || c == 0x7f)) {
        return raw;
      }
      URI u = new URI(raw);
      if (u.isAbsolute()) {
        return raw;
      }
      if (base != null) {
        return base.resolve(u).toString();
      }
      return raw;
    } catch (Exception e) {
      return raw;
    }
  }

  private static String statementText(Triple t, Set<String> explicitBlankNodes) {
    return nodeNT(t.getSubject(), explicitBlankNodes)
        + " "
        + nodeNT(t.getPredicate(), explicitBlankNodes)
        + " "
        + nodeNT(t.getObject(), explicitBlankNodes);
  }

  private static String nodeNT(Node n, Set<String> explicitBlankNodes) {
    if (n.isURI()) {
      return "<" + n.getURI() + ">";
    }
    if (n.isBlank()) {
      return blankText(n, explicitBlankNodes);
    }
    if (n.isLiteral()) {
      String lex = n.getLiteralLexicalForm();
      StringBuilder sb = new StringBuilder();
      sb.append('"');
      for (int i = 0; i < lex.length(); i++) {
        char c = lex.charAt(i);
        switch (c) {
          case '\\' -> sb.append("\\\\");
          case '"' -> sb.append("\\\"");
          case '\n' -> sb.append("\\n");
          case '\r' -> sb.append("\\r");
          case '\t' -> sb.append("\\t");
          default -> sb.append(c);
        }
      }
      sb.append('"');
      String lang = n.getLiteralLanguage();
      if (lang != null && !lang.isBlank()) {
        sb.append('@').append(lang);
      } else if (n.getLiteralDatatypeURI() != null
          && !n.getLiteralDatatypeURI().equals(XSDDatatype.XSDstring.getURI())) {
        sb.append("^^<").append(n.getLiteralDatatypeURI()).append('>');
      }
      return sb.toString();
    }
    return n.toString();
  }

  private static String blankText(Node n, Set<String> explicitBlankNodes) {
    String label = n.getBlankNodeLabel();
    if (label == null || label.isEmpty()) {
      return "[]";
    }
    if (label.startsWith("genid") && !explicitBlankNodes.contains(label)) {
      return "[]";
    }
    return "_:" + label;
  }

  private static String resourceText(Node n, Set<String> explicitBlankNodes) {
    if (n.isURI()) {
      return "<" + n.getURI() + ">";
    }
    if (n.isBlank()) {
      return blankText(n, explicitBlankNodes);
    }
    return n.toString();
  }
}
