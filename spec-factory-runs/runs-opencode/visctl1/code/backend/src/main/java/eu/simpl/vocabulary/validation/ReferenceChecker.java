package eu.simpl.vocabulary.validation;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.ReferenceData;
import eu.simpl.vocabulary.store.Rows.VocabRef;
import eu.simpl.vocabulary.store.Rows.VersionRef;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.jena.graph.Triple;
import org.springframework.stereotype.Component;

/**
 * The vocabulary reference check (D12, D47, D69, D145, D146, D171, D192, D198): a reference is a
 * namespace declared with @prefix or PREFIX. Internal references resolve against the store, external
 * ones give the externalReferenceSkipped warning unless they are registered, W3C namespaces or the
 * vocabulary's own namespace. Runs on the one store query per upload (Q5).
 */
@Component
public class ReferenceChecker {

    public record Warning(String code, String description, String location) {
    }

    public record Result(List<Issue> errors, List<Warning> warnings) {
    }

    private static final Pattern NAME = Pattern.compile("^[A-Z][a-zA-Z0-9]*$");
    private static final Pattern DIGITS = Pattern.compile("^[0-9]+$");
    private static final Set<String> W3C = Set.of(
            "http://www.w3.org/1999/02/22-rdf-syntax-ns",
            "http://www.w3.org/2000/01/rdf-schema",
            "http://www.w3.org/2002/07/owl",
            "http://www.w3.org/2001/XMLSchema",
            "http://www.w3.org/2004/02/skos/core");

    public Result check(TurtleSyntax.Parsed parsed, String baseIri, String currentName, String contentBase,
                        ReferenceData data) {
        List<Issue> errors = new ArrayList<>();
        List<Warning> warnings = new ArrayList<>();
        String contentPrefix = contentBase + "/content/";
        Set<String> seen = new LinkedHashSet<>();
        Set<String> subjectIris = new LinkedHashSet<>();
        for (Triple t : parsed.triples()) {
            if (t.getSubject().isURI()) {
                subjectIris.add(t.getSubject().getURI());
            }
        }
        for (TurtleSyntax.PrefixDecl decl : parsed.prefixes()) {
            String resolved = resolve(baseIri, decl.namespace());
            if (!seen.add(resolved)) {
                continue; // D145: each distinct namespace IRI is checked once, first declaration wins.
            }
            String location = "prefix '" + decl.prefix() + "' -> '" + decl.namespace() + "'";
            if (resolved.startsWith(contentPrefix)) {
                String rest = resolved.substring(contentPrefix.length());
                int end = rest.length();
                int slash = rest.indexOf('/');
                int hash = rest.indexOf('#');
                if (slash >= 0) {
                    end = Math.min(end, slash);
                }
                if (hash >= 0) {
                    end = Math.min(end, hash);
                }
                String name = rest.substring(0, end);
                if (name.isEmpty() || !NAME.matcher(name).matches()) {
                    // D69: no name, or a name that breaks the pattern, is external.
                    external(decl, resolved, location, subjectIris, data, warnings);
                    continue;
                }
                if (name.equals(currentName)) {
                    continue; // D12, D171: references to the vocabulary being created are ignored.
                }
                String remainder = rest.substring(name.length());
                String versionText = null;
                boolean badVersion = false;
                if (remainder.startsWith("/versions/")) {
                    String v = remainder.substring("/versions/".length());
                    int vEnd = v.length();
                    int vSlash = v.indexOf('/');
                    int vHash = v.indexOf('#');
                    if (vSlash >= 0) {
                        vEnd = Math.min(vEnd, vSlash);
                    }
                    if (vHash >= 0) {
                        vEnd = Math.min(vEnd, vHash);
                    }
                    v = v.substring(0, vEnd);
                    if (v.isEmpty() || !DIGITS.matcher(v).matches() || !fitsInt(v)) {
                        badVersion = true;
                        versionText = v;
                    } else {
                        versionText = v;
                    }
                }
                VocabRef vocab = data.vocabularies().get(name);
                if (badVersion) {
                    // D69, D192: a version segment that is not a positive integer is S7, as given.
                    errors.add(Problems.invalidInput("body", "vocabularyFile",
                            "Referenced internal vocabulary '" + name + "' version " + versionText
                                    + " does not exist.", location));
                    continue;
                }
                if (vocab == null) {
                    errors.add(Problems.invalidInput("body", "vocabularyFile",
                            versionText != null
                                    ? "Referenced internal vocabulary '" + name + "' version " + versionText
                                            + " does not exist."
                                    : "Referenced internal vocabulary '" + name + "' does not exist.",
                            location));
                    continue;
                }
                int target;
                if (versionText != null) {
                    int v = Integer.parseInt(versionText);
                    boolean exists = vocab.versions().stream().anyMatch(vr -> vr.number() == v);
                    if (!exists) {
                        errors.add(Problems.invalidInput("body", "vocabularyFile",
                                "Referenced internal vocabulary '" + name + "' version " + versionText
                                        + " does not exist.", location));
                        continue;
                    }
                    target = v;
                } else {
                    target = vocab.versions().stream().mapToInt(VersionRef::number).max().orElse(0);
                }
                VersionRef targetRef = vocab.versions().stream().filter(vr -> vr.number() == target).findFirst()
                        .orElse(null);
                String targetStatus = targetRef != null ? targetRef.status() : null;
                boolean effectivelyDeprecated = "DEPRECATED".equals(targetStatus)
                        || "DEPRECATED".equals(vocab.status());
                if (effectivelyDeprecated) {
                    // D47: the deprecated-reference warning.
                    StringBuilder description = new StringBuilder("Referenced internal vocabulary '").append(name)
                            .append("' version ").append(target).append(" is deprecated.");
                    if ("DEPRECATED".equals(vocab.status())) {
                        description.append(" The vocabulary '").append(name).append("' is deprecated.");
                    } else {
                        int latestActive = vocab.versions().stream()
                                .filter(vr -> "ACTIVE".equals(vr.status()) && vr.number() != target)
                                .mapToInt(VersionRef::number).max().orElse(-1);
                        if (latestActive > 0) {
                            description.append(" Use version ").append(latestActive)
                                    .append(", the latest ACTIVE version.");
                        }
                    }
                    warnings.add(new Warning("deprecatedVocabularyReference", description.toString(), location));
                }
            } else {
                external(decl, resolved, location, subjectIris, data, warnings);
            }
        }
        return new Result(errors, warnings);
    }

    private void external(TurtleSyntax.PrefixDecl decl, String resolved, String location, Set<String> subjectIris,
                          ReferenceData data, List<Warning> warnings) {
        String normalized = normalize(resolved);
        boolean registered = data.externalUris().stream().map(ReferenceChecker::normalize)
                .anyMatch(normalized::equals);
        if (registered || W3C.contains(normalized)) {
            return;
        }
        for (String subject : subjectIris) {
            if (subject.startsWith(resolved)) {
                return; // D12: the vocabulary's own namespace.
            }
        }
        warnings.add(new Warning("externalReferenceSkipped",
                "Cannot resolve external namespace '" + decl.namespace()
                        + "' because no cached external vocabulary is registered.",
                location));
    }

    /** D30, D73: comparisons remove one trailing '#' or '/'. */
    public static String normalize(String uri) {
        if (uri != null && (uri.endsWith("#") || uri.endsWith("/"))) {
            return uri.substring(0, uri.length() - 1);
        }
        return uri;
    }

    static String resolve(String baseIri, String declared) {
        try {
            return URI.create(baseIri).resolve(declared).toString();
        } catch (IllegalArgumentException e) {
            return declared;
        }
    }

    private static boolean fitsInt(String digits) {
        try {
            long v = Long.parseLong(digits);
            return v >= 1 && v <= Integer.MAX_VALUE;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
