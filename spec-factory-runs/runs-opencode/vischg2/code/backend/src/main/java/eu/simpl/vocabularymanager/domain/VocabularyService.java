package eu.simpl.vocabularymanager.domain;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.LatestInfo;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import eu.simpl.vocabularymanager.store.StoreModels.ReceiptTarget;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;

/**
 * The business logic of the component: creation, versioning, the status machine (D3, D4), the
 * searches (D38) and external vocabularies (D30, D41). Writes are conditional store updates with
 * up to 5 retries inside the time budget (D82, D157); content validation runs once per request,
 * before the write (D92).
 */
@Service
public class VocabularyService {

    static final int MAX_ATTEMPTS = 6; // 1 initial + 5 retries (D82)
    static final long[] BACKOFF_MS = {50, 100, 200, 400, 800}; // D157

    private final VocabularyRepository repository;
    private final AppProperties properties;

    public VocabularyService(VocabularyRepository repository, AppProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public record CreatedVersion(VersionRow version, List<ValidationResult.Warning> warnings) {}

    public record SearchItem(
            String href, String contentHref, String name, int version, String status, boolean latest) {}

    public record SearchRef(String name, Integer version) {}

    // ---------------------------------------------------------------- reads

    public Page<VocabularyRow> listVocabularies(
            VocabularyRepository.VocabularyFilter filter, String sort, int page, int pageSize) {
        return repository.listVocabularies(filter, sort, page, pageSize);
    }

    public VocabularyRow getVocabularyOr404(String name) {
        return repository.getVocabulary(name).orElseThrow(() -> Problems.vocabularyNotFound(name));
    }

    public Page<VersionRow> listVersions(String name, String sort, int page, int pageSize) {
        if (repository.getVocabulary(name).isEmpty()) {
            throw Problems.vocabularyNotFound(name);
        }
        return repository.listVersions(name, sort, page, pageSize);
    }

    public VersionRow getVersionOr404(String name, int version) {
        if (repository.getVocabulary(name).isEmpty()) {
            throw Problems.vocabularyNotFound(name);
        }
        return repository
                .getVersion(name, version)
                .orElseThrow(() -> Problems.versionNotFound(name, Integer.toString(version)));
    }

    public byte[] getContentOr404(String name, Integer version) {
        if (repository.getVocabulary(name).isEmpty()) {
            throw Problems.vocabularyNotFound(name);
        }
        if (version != null && repository.getVersion(name, version).isEmpty()) {
            throw Problems.versionNotFound(name, Integer.toString(version));
        }
        return repository
                .getContent(name, version)
                .orElseThrow(() -> Problems.versionNotFound(name, String.valueOf(version)));
    }

    // ---------------------------------------------------------------- create

    public CreatedVersion createVocabulary(
            String name, String description, String changelog, byte[] file, String createdBy) {
        if (repository.findVocabularyNameCaseInsensitive(name).isPresent()) {
            throw Problems.conflict("Vocabulary with name '" + name + "' already exists.");
        }
        // D57: relative IRIs resolve against the content URL of the new version, treated as a
        // directory base (trailing slash) so that './' resolves under the version URL (D171).
        String baseIri = contentBase() + "/content/" + name + "/versions/1/";
        ValidationResult validation = validate(file, baseIri, name);
        if (validation.hasErrors()) {
            throw validationProblem(validation);
        }
        String now = Names.nowIso();
        String hash = sha256(file);
        String contentBase64 = java.util.Base64.getEncoder().encodeToString(file);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            if (attempt > 0) {
                backoff(attempt - 1);
            }
            String receiptId = UUID.randomUUID().toString();
            Optional<ReceiptTarget> written = repository.createVocabulary(
                    name, description, changelog, createdBy, now, hash, contentBase64, receiptId);
            if (written.isPresent()) {
                VersionRow row = repository.getVersion(name, 1).orElseThrow();
                return new CreatedVersion(row, validation.orderedWarnings());
            }
            // The guard failed: someone created the same name first (D43).
            if (repository.findVocabularyNameCaseInsensitive(name).isPresent()) {
                throw Problems.conflict("Vocabulary with name '" + name + "' already exists.");
            }
        }
        throw Problems.storeUnavailable();
    }

    public CreatedVersion createVersion(
            String name, String description, String changelog, byte[] file, String createdBy) {
        VocabularyRow vocabulary = getVocabularyOr404(name);
        LatestInfo latest = repository.latestVersionInfo(name).orElseThrow(() -> Problems.vocabularyNotFound(name));
        String hash = sha256(file);
        if (hash.equals(latest.contentHash()) && description.equals(latest.description())) {
            throw Problems.conflict("Version "
                    + latest.version()
                    + " of vocabulary '"
                    + name
                    + "' already has this content and description.");
        }
        String baseIri = contentBase() + "/content/" + name + "/versions/" + (latest.version() + 1) + "/";
        ValidationResult validation = validate(file, baseIri, name);
        if (validation.hasErrors()) {
            throw validationProblem(validation);
        }
        String contentBase64 = java.util.Base64.getEncoder().encodeToString(file);
        int expected = latest.version();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            if (attempt > 0) {
                backoff(attempt - 1);
                expected = repository
                        .latestVersionInfo(name)
                        .map(LatestInfo::version)
                        .orElse(expected);
            }
            String now = Names.nowIso();
            String cutoff = Names.isoAt(Instant.now().minus(1, ChronoUnit.HOURS));
            String receiptId = UUID.randomUUID().toString();
            Optional<ReceiptTarget> written = repository.createVersion(
                    name, expected, description, changelog, createdBy, now, cutoff, hash, contentBase64, receiptId);
            if (written.isPresent() && written.get().version() != null) {
                VersionRow row = repository
                        .getVersion(name, written.get().version())
                        .orElseThrow(() -> Problems.storeUnavailable());
                return new CreatedVersion(row, validation.orderedWarnings());
            }
        }
        throw Problems.storeUnavailable();
    }

    // ---------------------------------------------------------------- status machine (D3, D4, D160)

    public VocabularyRow patchVocabularyStatus(String name, String target) {
        VocabularyRow vocabulary = getVocabularyOr404(name);
        String current = vocabulary.status();
        if (current.equals(target)) {
            throw Problems.conflict("Vocabulary is already in status " + current);
        }
        String expected = current;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            if (attempt > 0) {
                backoff(attempt - 1);
            }
            String now = Names.nowIso();
            String cutoff = Names.isoAt(Instant.now().minus(1, ChronoUnit.HOURS));
            String receiptId = UUID.randomUUID().toString();
            Optional<ReceiptTarget> written =
                    repository.patchVocabularyStatus(name, expected, target, now, cutoff, receiptId);
            if (written.isPresent()) {
                return getVocabularyOr404(name);
            }
            Optional<String> status = repository.vocabularyStatus(name);
            if (status.isEmpty()) {
                throw Problems.vocabularyNotFound(name);
            }
            if (status.get().equals(target)) {
                throw Problems.conflict("Vocabulary is already in status " + target);
            }
            expected = status.get();
        }
        throw Problems.storeUnavailable();
    }

    public VersionRow patchVersionStatus(String name, int version, String target) {
        VersionRow row = getVersionOr404(name, version);
        String current = row.status();
        if (current.equals(target)) {
            // D216: the same-status text of D4 comes first, also for old data.
            throw Problems.conflict("Vocabulary version is already in status " + current);
        }
        // D216: no version of a DEPRECATED vocabulary can be made ACTIVE.
        if (target.equals("ACTIVE") && vocabularyIsDeprecated(name)) {
            throw Problems.deprecatedVocabularyConflict(name);
        }
        String expected = current;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            if (attempt > 0) {
                backoff(attempt - 1);
            }
            String now = Names.nowIso();
            String cutoff = Names.isoAt(Instant.now().minus(1, ChronoUnit.HOURS));
            String receiptId = UUID.randomUUID().toString();
            Optional<ReceiptTarget> written =
                    repository.patchVersionStatus(name, version, expected, target, now, cutoff, receiptId);
            if (written.isPresent()) {
                return getVersionOr404(name, version);
            }
            Optional<String> status = repository.versionStatus(name, version);
            if (status.isEmpty()) {
                if (repository.getVocabulary(name).isEmpty()) {
                    throw Problems.vocabularyNotFound(name);
                }
                throw Problems.versionNotFound(name, Integer.toString(version));
            }
            if (status.get().equals(target)) {
                throw Problems.conflict("Vocabulary version is already in status " + target);
            }
            // D216: the guard of the store update also holds the vocabulary status, so a
            // vocabulary deprecated while this request waited is answered here, and no
            // version is made ACTIVE after it.
            if (target.equals("ACTIVE") && vocabularyIsDeprecated(name)) {
                throw Problems.deprecatedVocabularyConflict(name);
            }
            expected = status.get();
        }
        throw Problems.storeUnavailable();
    }

    private boolean vocabularyIsDeprecated(String name) {
        return repository.vocabularyStatus(name).map("DEPRECATED"::equals).orElse(false);
    }

    // ---------------------------------------------------------------- searches (D38)

    public List<SearchItem> searchInternal(List<SearchRef> refs) {
        // Deduplicate, keeping the first position (D38).
        Map<String, SearchRef> unique = new LinkedHashMap<>();
        for (SearchRef ref : refs) {
            unique.putIfAbsent(ref.name() + "|" + ref.version(), ref);
        }
        List<String> latestNames = new ArrayList<>();
        List<String> versionNames = new ArrayList<>();
        List<Integer> versions = new ArrayList<>();
        for (SearchRef ref : unique.values()) {
            if (ref.version() == null) {
                latestNames.add(ref.name());
            } else {
                versionNames.add(ref.name());
                versions.add(ref.version());
            }
        }
        Map<String, VocabularyRepository.LatestStatus> latest = repository.searchLatestStatuses(latestNames);
        Map<String, String> versionStatus = new LinkedHashMap<>();
        Map<String, String> versionVocStatus = new LinkedHashMap<>();
        for (Map<String, String> row : repository.searchVersionRows(versionNames, versions)) {
            versionStatus.put(row.get("name") + "|" + row.get("version"), row.get("verStatus"));
            versionVocStatus.put(row.get("name") + "|" + row.get("version"), row.get("vocStatus"));
        }
        List<SearchItem> items = new ArrayList<>();
        for (SearchRef ref : unique.values()) {
            if (ref.version() == null) {
                VocabularyRepository.LatestStatus status = latest.get(ref.name());
                if (status == null) {
                    continue; // missing names are left out (D38)
                }
                items.add(new SearchItem(
                        "/vocabularies/" + ref.name() + "/versions/" + status.latestVersion(),
                        contentBase() + "/content/" + ref.name() + "/versions/" + status.latestVersion(),
                        ref.name(),
                        status.latestVersion(),
                        status.vocabularyStatus(),
                        true));
            } else {
                String key = ref.name() + "|" + ref.version();
                String status = versionStatus.get(key);
                if (status == null) {
                    continue;
                }
                items.add(new SearchItem(
                        "/vocabularies/" + ref.name() + "/versions/" + ref.version(),
                        contentBase() + "/content/" + ref.name() + "/versions/" + ref.version(),
                        ref.name(),
                        ref.version(),
                        status,
                        false));
            }
        }
        return items;
    }

    // ---------------------------------------------------------------- external vocabularies

    public Page<ExternalRow> listExternal(int page, int pageSize) {
        return repository.listExternal(page, pageSize);
    }

    public ExternalRow getExternalOr404(String name) {
        return repository.getExternal(name).orElseThrow(() -> Problems.externalNotFoundByName(name));
    }

    public void deleteExternal(String name) {
        if (repository.getExternal(name).isEmpty()) {
            throw Problems.externalNotFoundByName(name);
        }
        repository.deleteExternal(name);
    }

    public record RegisteredExternal(ExternalRow external) {}

    public ExternalRow registerExternal(
            String name,
            String namespaceUri,
            List<String> aliasUris,
            String sourceUri,
            String description,
            byte[] file,
            String createdBy) {
        // Registration checks Turtle syntax only (D30): no semantic validation, no warnings.
        TurtleDocument doc = TurtleDocument.parse(file, namespaceUri);
        if (doc.hasSyntaxError()) {
            ValidationResult result = new ValidationResult();
            result.addIssue(
                    TurtleDocument.syntaxIssue(doc.syntaxError()).detail(),
                    TurtleDocument.syntaxIssue(doc.syntaxError()).location(),
                    0);
            throw validationProblem(result);
        }
        if (doc.triples().isEmpty()) {
            ValidationResult result = new ValidationResult();
            result.addIssue("Vocabulary contains no statements", "document", 0);
            throw validationProblem(result);
        }
        String namespaceKey = Names.normalizeUri(namespaceUri);
        List<String> aliasKeys = new ArrayList<>();
        for (String alias : aliasUris) {
            aliasKeys.add(Names.normalizeUri(alias));
        }
        throwIfConflict(name, namespaceUri, namespaceKey, aliasUris, aliasKeys);
        String hash = sha256(file);
        String contentBase64 = java.util.Base64.getEncoder().encodeToString(file);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            if (attempt > 0) {
                backoff(attempt - 1);
            }
            String now = Names.nowIso();
            String cutoff = Names.isoAt(Instant.now().minus(1, ChronoUnit.HOURS));
            String receiptId = UUID.randomUUID().toString();
            Optional<ReceiptTarget> written = repository.registerExternal(
                    name,
                    namespaceUri,
                    namespaceKey,
                    aliasUris,
                    aliasKeys,
                    sourceUri,
                    description,
                    createdBy,
                    now,
                    cutoff,
                    hash,
                    contentBase64,
                    receiptId);
            if (written.isPresent()) {
                return getExternalOr404(name);
            }
            throwIfConflict(name, namespaceUri, namespaceKey, aliasUris, aliasKeys);
        }
        throw Problems.storeUnavailable();
    }

    private void throwIfConflict(
            String name, String namespaceUri, String namespaceKey, List<String> aliasUris, List<String> aliasKeys) {
        List<eu.simpl.vocabularymanager.store.StoreModels.ExternalConflict> conflicts =
                repository.externalConflicts(name, namespaceKey, aliasKeys);
        if (conflicts.isEmpty()) {
            return;
        }
        Set<String> kinds = new LinkedHashSet<>();
        Set<String> values = new LinkedHashSet<>();
        for (var conflict : conflicts) {
            kinds.add(conflict.kind());
            values.add(conflict.value());
        }
        // The check order is name, namespace URI, then alias URIs in request order (D147).
        if (kinds.contains("name")) {
            throw Problems.conflict("An external vocabulary with name '" + name + "' is already registered.");
        }
        if (kinds.contains("namespace")) {
            throw Problems.conflict(
                    "An external vocabulary with namespace or alias '" + namespaceUri + "' is already registered.");
        }
        for (int i = 0; i < aliasUris.size(); i++) {
            if (values.contains(aliasKeys.get(i))) {
                throw Problems.conflict("An external vocabulary with namespace or alias '"
                        + aliasUris.get(i)
                        + "' is already registered.");
            }
        }
    }

    public record ExternalContent(String name, byte[] content) {}

    public ExternalContent externalContentByNamespace(String namespaceUri) {
        String key = Names.normalizeUri(namespaceUri);
        Map<String, ExternalRow> found = repository.findExternalByKeys(List.of(key));
        ExternalRow row = found.get(key);
        if (row == null) {
            throw Problems.externalNotFoundByNamespace(namespaceUri);
        }
        byte[] content = repository
                .getExternalContent(row.name())
                .orElseThrow(() -> Problems.externalNotFoundByNamespace(namespaceUri));
        return new ExternalContent(row.name(), content);
    }

    public byte[] externalContentByNameOr404(String name) {
        ExternalRow row = getExternalOr404(name);
        return repository.getExternalContent(row.name()).orElseThrow(() -> Problems.externalNotFoundByName(name));
    }

    public List<ExternalRow> searchExternal(List<String> namespaceUris, List<String> aliasUris) {
        List<String> keys = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String uri : namespaceUris) {
            String key = Names.normalizeUri(uri);
            if (seen.add(key)) {
                keys.add(key);
            }
        }
        for (String uri : aliasUris) {
            String key = Names.normalizeUri(uri);
            if (seen.add(key)) {
                keys.add(key);
            }
        }
        Map<String, ExternalRow> found = repository.findExternalByKeys(keys);
        List<ExternalRow> items = new ArrayList<>();
        Set<String> added = new LinkedHashSet<>();
        for (String key : keys) {
            ExternalRow row = found.get(key);
            if (row != null && added.add(row.name())) {
                items.add(row);
            }
        }
        return items;
    }

    // ---------------------------------------------------------------- helpers

    /** Syntax then semantics then references (D9, D12); the reference check asks the store once. */
    public ValidationResult validate(byte[] file, String baseIri, String ownName) {
        ValidationResult result = new ValidationResult();
        TurtleDocument doc = TurtleDocument.parse(file, baseIri);
        if (doc.hasSyntaxError()) {
            var issue = TurtleDocument.syntaxIssue(doc.syntaxError());
            result.addIssue(issue.detail(), issue.location(), issue.position());
            return result;
        }
        ValidationEngine.checkSemantics(doc, result);
        ReferenceChecker.checkReferences(doc, contentBase(), ownName, repository, result);
        return result;
    }

    static eu.simpl.vocabularymanager.error.ProblemException validationProblem(ValidationResult validation) {
        List<eu.simpl.vocabularymanager.error.ProblemIssue> issues = new ArrayList<>();
        for (ValidationResult.Issue issue : validation.orderedIssues()) {
            issues.add(eu.simpl.vocabularymanager.error.ProblemIssue.invalidInput(
                    "vocabularyFile", issue.detail(), issue.location()));
        }
        return Problems.validationFailed(issues, validation.truncated());
    }

    public String contentBase() {
        return properties.contentBase();
    }

    public static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static void backoff(int retryIndex) {
        long base = BACKOFF_MS[Math.min(retryIndex, BACKOFF_MS.length - 1)];
        long jitter = (long) (base * 0.5 * ThreadLocalRandom.current().nextDouble());
        try {
            Thread.sleep(base + jitter);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
