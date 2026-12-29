package eu.simpl.vocabulary.validation;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.ReferenceData;
import eu.simpl.vocabulary.store.StoreClient;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The two validation steps of D9 on every create: syntax, then semantic (S1 to S7), with the
 * warnings of D10/D11/D12. At most 1000 issues, the first in file order, then truncated (D125).
 */
@Component
public class ValidationService {

    public static final int MAX_ISSUES = 1000;

    public record Outcome(List<Issue> issues, List<ReferenceChecker.Warning> warnings, boolean truncated) {
        public boolean hasErrors() {
            return !issues.isEmpty();
        }
    }

    private final TurtleSyntax syntax;
    private final SemanticValidator semantic;
    private final ReferenceChecker references;
    private final StoreClient store;

    public ValidationService(TurtleSyntax syntax, SemanticValidator semantic, ReferenceChecker references,
                             StoreClient store) {
        this.syntax = syntax;
        this.semantic = semantic;
        this.references = references;
        this.store = store;
    }

    /**
     * Validates the content. Throws the 400 VocabularyValidationProblem on a syntax error or on
     * semantic errors; otherwise returns the warnings.
     */
    public List<ReferenceChecker.Warning> validateOrThrow(byte[] content, String baseIri, String currentName,
                                                          String contentBase) {
        Outcome outcome = validate(content, baseIri, currentName, contentBase);
        if (outcome.hasErrors()) {
            throw Problems.validation(outcome.issues(), outcome.truncated());
        }
        return outcome.warnings();
    }

    public Outcome validate(byte[] content, String baseIri, String currentName, String contentBase) {
        TurtleSyntax.Parsed parsed;
        try {
            parsed = syntax.parse(content, baseIri);
        } catch (TurtleSyntax.SyntaxError e) {
            String location = "line " + e.line() + (e.column() != null ? ", column " + e.column() : "");
            Issue issue = Problems.invalidInput("body", "vocabularyFile", "Encountered invalid Turtle syntax.",
                    location);
            return new Outcome(List.of(issue), List.of(), false);
        }
        List<Issue> issues = new ArrayList<>(semantic.validate(parsed));
        List<String> names = internalNames(parsed, baseIri, currentName, contentBase);
        ReferenceData data = store.referenceData(names);
        ReferenceChecker.Result refResult = references.check(parsed, baseIri, currentName, contentBase, data);
        issues.addAll(refResult.errors());
        boolean truncated = issues.size() > MAX_ISSUES;
        if (truncated) {
            issues = new ArrayList<>(issues.subList(0, MAX_ISSUES));
        }
        return new Outcome(issues, refResult.warnings(), truncated);
    }

    /** The distinct internal vocabulary names referenced by the prefixes, for the one store query. */
    private List<String> internalNames(TurtleSyntax.Parsed parsed, String baseIri, String currentName,
                                       String contentBase) {
        String contentPrefix = contentBase + "/content/";
        List<String> names = new ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (TurtleSyntax.PrefixDecl decl : parsed.prefixes()) {
            String resolved = ReferenceChecker.resolve(baseIri, decl.namespace());
            if (!seen.add(resolved) || !resolved.startsWith(contentPrefix)) {
                continue;
            }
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
            if (!name.isEmpty() && name.matches("^[A-Z][a-zA-Z0-9]*$") && !name.equals(currentName)
                    && !names.contains(name)) {
                names.add(name);
            }
        }
        return names;
    }
}
