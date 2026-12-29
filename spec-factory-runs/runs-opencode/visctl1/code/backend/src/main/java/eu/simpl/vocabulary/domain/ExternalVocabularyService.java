package eu.simpl.vocabulary.domain;

import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.ExternalRow;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Sparql;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.validation.ReferenceChecker;
import eu.simpl.vocabulary.validation.TurtleSyntax;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * The external vocabulary (CDM ExternalVocabulary): registration with a Turtle syntax check only
 * (D30, D41), the conflict order of D147, hard delete (D41, D42).
 */
@Service
public class ExternalVocabularyService {

    private final StoreClient store;
    private final TurtleSyntax syntax;

    public ExternalVocabularyService(StoreClient store, TurtleSyntax syntax) {
        this.store = store;
        this.syntax = syntax;
    }

    public Page<ExternalRow> list(int page, int pageSize) {
        return store.listExternal(page, pageSize);
    }

    public ExternalRow require(String name) {
        return store.findExternal(name).orElseThrow(() -> Problems.externalNotFound(name));
    }

    public record Content(byte[] bytes, String filename) {
    }

    public Content contentByName(String name) {
        ExternalRow row = require(name);
        String text = store.externalContent(row.iri()).orElseThrow(Problems::internalError);
        return new Content(text.getBytes(StandardCharsets.UTF_8), row.name() + ".ttl");
    }

    public Content contentByNamespace(String namespaceUri) {
        String normalized = ReferenceChecker.normalize(namespaceUri);
        for (ExternalRow row : store.allExternal()) {
            if (matches(row, normalized)) {
                String text = store.externalContent(row.iri()).orElseThrow(Problems::internalError);
                return new Content(text.getBytes(StandardCharsets.UTF_8), row.name() + ".ttl");
            }
        }
        throw Problems.externalNamespaceNotFound(namespaceUri);
    }

    private static boolean matches(ExternalRow row, String normalized) {
        if (ReferenceChecker.normalize(row.namespaceUri()).equals(normalized)) {
            return true;
        }
        return row.aliasUris().stream().map(ReferenceChecker::normalize).anyMatch(normalized::equals);
    }

    /**
     * The external search of D38: results in the order of the first matching URI, namespaceUris
     * before aliasUris, an external vocabulary matched by several URIs appears once.
     */
    public List<ExternalRow> search(List<String> namespaceUris, List<String> aliasUris) {
        List<ExternalRow> all = store.allExternal();
        List<ExternalRow> results = new ArrayList<>();
        Set<String> added = new LinkedHashSet<>();
        for (String uri : namespaceUris) {
            String normalized = ReferenceChecker.normalize(uri);
            for (ExternalRow row : all) {
                if (ReferenceChecker.normalize(row.namespaceUri()).equals(normalized) && added.add(row.iri())) {
                    results.add(row);
                }
            }
        }
        for (String uri : aliasUris) {
            String normalized = ReferenceChecker.normalize(uri);
            for (ExternalRow row : all) {
                boolean match = ReferenceChecker.normalize(row.namespaceUri()).equals(normalized)
                        || row.aliasUris().stream().map(ReferenceChecker::normalize).anyMatch(normalized::equals);
                if (match && added.add(row.iri())) {
                    results.add(row);
                }
            }
        }
        return results;
    }

    public record Registration(String name, String namespaceUri, List<String> aliasUris, String sourceUri,
                               String description, byte[] content) {
    }

    public ExternalRow register(Registration registration, String createdBy) {
        // D147: the conflict checks run in this order and stop at the first conflict.
        confirmNoConflict(registration);
        // D30, D41, D70: registration checks Turtle syntax only; an empty file is rejected.
        TurtleSyntax.Parsed parsed;
        try {
            parsed = syntax.parse(registration.content(), registration.namespaceUri());
        } catch (TurtleSyntax.SyntaxError e) {
            String location = "line " + e.line() + (e.column() != null ? ", column " + e.column() : "");
            throw Problems.validation(List.of(Problems.invalidInput("body", "vocabularyFile",
                    "Encountered invalid Turtle syntax.", location)), false);
        }
        if (parsed.triples().isEmpty()) {
            throw Problems.validation(List.of(Problems.invalidInput("body", "vocabularyFile",
                    "Vocabulary contains no statements", "document")), false);
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String requestId = UUID.randomUUID().toString();
        ExternalRow row = new ExternalRow(Sparql.externalIri(registration.name()), registration.name(),
                registration.namespaceUri(), registration.aliasUris(), registration.sourceUri(),
                registration.description(), createdBy, now, requestId);
        store.insertExternalConditional(row, new String(registration.content(), StandardCharsets.UTF_8), now,
                requestId);
        Optional<ExternalRow> readBack = store.findExternalIgnoreCase(registration.name());
        if (readBack.isEmpty()) {
            throw Problems.storeUnavailable();
        }
        if (!requestId.equals(readBack.get().requestId())) {
            // Someone else won the race: report the conflict of D147.
            confirmNoConflict(registration);
            throw Problems.storeUnavailable();
        }
        return readBack.get();
    }

    private void confirmNoConflict(Registration registration) {
        if (store.findExternalIgnoreCase(registration.name()).isPresent()) {
            throw Problems.conflict(
                    "An external vocabulary with name '" + registration.name() + "' is already registered.");
        }
        List<ExternalRow> all = store.allExternal();
        String ns = ReferenceChecker.normalize(registration.namespaceUri());
        for (ExternalRow row : all) {
            if (ReferenceChecker.normalize(row.namespaceUri()).equals(ns)) {
                throw Problems.conflict("An external vocabulary with namespace or alias '"
                        + registration.namespaceUri() + "' is already registered.");
            }
        }
        Set<String> seenAliases = new LinkedHashSet<>();
        seenAliases.add(ns);
        for (String alias : registration.aliasUris()) {
            String normalized = ReferenceChecker.normalize(alias);
            if (!seenAliases.add(normalized)) {
                // D56: an alias equal to the namespace URI or repeating another alias is 400.
                throw Problems.inputValidation(Problems.schemaViolation("body", "aliasUris",
                        "The alias URI equals the namespace URI or another alias URI.", alias));
            }
            for (ExternalRow row : all) {
                if (matches(row, normalized)) {
                    throw Problems.conflict("An external vocabulary with namespace or alias '" + alias
                            + "' is already registered.");
                }
            }
        }
    }

    public void delete(String name) {
        ExternalRow row = require(name);
        store.deleteExternal(row.iri());
    }
}
