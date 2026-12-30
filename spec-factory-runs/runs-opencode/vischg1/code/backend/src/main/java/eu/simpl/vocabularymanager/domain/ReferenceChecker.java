package eu.simpl.vocabularymanager.domain;

import eu.simpl.vocabularymanager.store.StoreModels.ReferenceRow;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The reference check of D12: every namespace declared with @prefix or PREFIX is classified as
 * internal or external. Internal references to a missing vocabulary or version are S7 errors;
 * references to an effectively deprecated version are S8 errors (D212, the text of D47) and
 * unresolvable external namespaces are warnings (D10). The store is asked once per upload (Q5).
 */
public final class ReferenceChecker {

    static final String CONTENT_PATH = "/content/";
    static final Set<String> W3C_NAMESPACES = Set.of(
            "http://www.w3.org/1999/02/22-rdf-syntax-ns",
            "http://www.w3.org/2000/01/rdf-schema",
            "http://www.w3.org/2002/07/owl",
            "http://www.w3.org/2001/XMLSchema",
            "http://www.w3.org/2004/02/skos/core");

    private ReferenceChecker() {}

    private record InternalRef(String name, Integer version, TurtleDocument.PrefixDecl decl) {}

    private record ExternalRef(String key, TurtleDocument.PrefixDecl decl) {}

    /**
     * Checks the references of the document. contentBase is the configured content base URL (E2),
     * ownName the vocabulary being created or versioned (its references are ignored, D12).
     */
    public static void checkReferences(
            TurtleDocument doc,
            String contentBase,
            String ownName,
            VocabularyRepository repository,
            ValidationResult result) {
        List<InternalRef> internal = new ArrayList<>();
        List<ExternalRef> external = new ArrayList<>();
        List<String> subjectIris = doc.subjectIris();
        String contentPrefix = contentBase + CONTENT_PATH;

        for (TurtleDocument.PrefixDecl decl : doc.distinctPrefixes()) {
            String resolved = decl.resolved();
            if (resolved.startsWith(contentPrefix)) {
                String rest = resolved.substring(contentPrefix.length());
                int cut = firstDelimiter(rest);
                String name = cut < 0 ? rest : rest.substring(0, cut);
                if (name.isEmpty() || !Names.validName(name)) {
                    // No name, or a name that breaks D37's pattern: external (D69).
                    addExternal(external, decl, resolved, subjectIris);
                    continue;
                }
                String remainder = cut < 0 ? "" : rest.substring(cut);
                if (remainder.startsWith("/versions/")) {
                    String vseg = remainder.substring("/versions/".length());
                    int vcut = firstDelimiter(vseg);
                    if (vcut >= 0) {
                        vseg = vseg.substring(0, vcut);
                    }
                    Integer version = Names.parseInteger(vseg, 1, Names.MAX_INT);
                    if (version == null) {
                        // A version that is not a positive integer is S7 with the text as given (D69, D192).
                        result.addIssue(
                                "Referenced internal vocabulary '" + name + "' version " + vseg + " does not exist.",
                                TurtleDocument.prefixLocation(decl),
                                decl.position());
                        continue;
                    }
                    if (!name.equals(ownName)) {
                        internal.add(new InternalRef(name, version, decl));
                    }
                } else {
                    // No version, or any further path under the name: the latest version (D12, D146).
                    if (!name.equals(ownName)) {
                        internal.add(new InternalRef(name, null, decl));
                    }
                }
            } else {
                addExternal(external, decl, resolved, subjectIris);
            }
        }

        if (internal.isEmpty() && external.isEmpty()) {
            return;
        }

        // The one store query of the reference check (Q5).
        Set<String> names = new LinkedHashSet<>();
        for (InternalRef ref : internal) {
            names.add(ref.name());
        }
        Set<String> keys = new LinkedHashSet<>();
        for (ExternalRef ref : external) {
            keys.add(ref.key());
        }
        List<ReferenceRow> rows = repository.referenceCheck(new ArrayList<>(names), new ArrayList<>(keys));

        Map<String, List<ReferenceRow>> byName = new LinkedHashMap<>();
        Set<String> registeredKeys = new LinkedHashSet<>();
        for (ReferenceRow row : rows) {
            if (row.name() != null) {
                byName.computeIfAbsent(row.name(), k -> new ArrayList<>()).add(row);
            } else if (row.externalKey() != null) {
                registeredKeys.add(row.externalKey());
            }
        }

        for (InternalRef ref : internal) {
            checkInternal(ref, byName.get(ref.name()), result);
        }
        for (ExternalRef ref : external) {
            if (!registeredKeys.contains(ref.key())) {
                result.addWarning(
                        "externalReferenceSkipped",
                        "Cannot resolve external namespace '"
                                + ref.decl().declared()
                                + "' because no cached external vocabulary is registered.",
                        TurtleDocument.prefixLocation(ref.decl()),
                        ref.decl().position());
            }
        }
    }

    private static void addExternal(
            List<ExternalRef> external, TurtleDocument.PrefixDecl decl, String resolved, List<String> subjectIris) {
        String normalized = Names.normalizeUri(resolved);
        if (W3C_NAMESPACES.contains(normalized)) {
            return; // D198: recognised by namespace IRI, never by prefix name.
        }
        for (String subject : subjectIris) {
            if (subject.startsWith(resolved) || subject.startsWith(normalized)) {
                return; // The vocabulary's own namespace (D12).
            }
        }
        external.add(new ExternalRef(normalized, decl));
    }

    private static void checkInternal(InternalRef ref, List<ReferenceRow> rows, ValidationResult result) {
        String location = TurtleDocument.prefixLocation(ref.decl());
        if (rows == null || rows.isEmpty()) {
            // The vocabulary does not exist (D47).
            if (ref.version() != null) {
                result.addIssue(
                        "Referenced internal vocabulary '"
                                + ref.name()
                                + "' version "
                                + ref.version()
                                + " does not exist.",
                        location,
                        ref.decl().position());
            } else {
                result.addIssue(
                        "Referenced internal vocabulary '" + ref.name() + "' does not exist.",
                        location,
                        ref.decl().position());
            }
            return;
        }
        String vocabularyStatus = rows.get(0).vocabularyStatus();
        int latestVersion =
                rows.get(0).latestVersion() == null ? 0 : rows.get(0).latestVersion();
        Map<Integer, String> versionStatuses = new LinkedHashMap<>();
        for (ReferenceRow row : rows) {
            if (row.version() != null) {
                versionStatuses.put(row.version(), row.versionStatus());
            }
        }
        int referenced = ref.version() != null ? ref.version() : latestVersion;
        if (ref.version() != null && !versionStatuses.containsKey(ref.version())) {
            result.addIssue(
                    "Referenced internal vocabulary '" + ref.name() + "' version " + ref.version() + " does not exist.",
                    location,
                    ref.decl().position());
            return;
        }
        String versionStatus = versionStatuses.get(referenced);
        boolean effectivelyDeprecated = "DEPRECATED".equals(versionStatus) || "DEPRECATED".equals(vocabularyStatus);
        if (!effectivelyDeprecated) {
            return;
        }
        // The deprecated-reference error (D212, text of D47): one issue per reference, in the
        // same response as every other semantic error; nothing is stored.
        StringBuilder description = new StringBuilder(
                "Referenced internal vocabulary '" + ref.name() + "' version " + referenced + " is deprecated.");
        if ("DEPRECATED".equals(vocabularyStatus)) {
            description.append(" The vocabulary '").append(ref.name()).append("' is deprecated.");
        } else {
            Integer latestActive = null;
            for (Map.Entry<Integer, String> entry : versionStatuses.entrySet()) {
                if ("ACTIVE".equals(entry.getValue())
                        && entry.getKey() != referenced
                        && (latestActive == null || entry.getKey() > latestActive)) {
                    latestActive = entry.getKey();
                }
            }
            if (latestActive != null) {
                description.append(" Use version ").append(latestActive).append(", the latest ACTIVE version.");
            }
        }
        result.addIssue(description.toString(), location, ref.decl().position());
    }

    private static int firstDelimiter(String text) {
        int slash = text.indexOf('/');
        int hash = text.indexOf('#');
        if (slash < 0) {
            return hash;
        }
        if (hash < 0) {
            return slash;
        }
        return Math.min(slash, hash);
    }
}
