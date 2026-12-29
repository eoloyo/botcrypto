package eu.simpl.vocabulary.domain;

import eu.simpl.vocabulary.config.AppProperties;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.NameVersion;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Rows.VersionRow;
import eu.simpl.vocabulary.store.Rows.VocabularyRow;
import eu.simpl.vocabulary.store.Sparql;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.validation.ReferenceChecker;
import eu.simpl.vocabulary.validation.ValidationService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * The vocabulary aggregate (CDM InternalVocabulary with its InternalVocabularyVersion).
 * Two stored statuses (D3), the version transitions of D4, nothing stored on failure (D8),
 * conditional store writes with retries (D82, D157).
 */
@Service
public class VocabularyService {

    private static final long[] BACKOFF_MS = {50, 100, 200, 400, 800};
    private static final int MAX_ATTEMPTS = 6;

    private final StoreClient store;
    private final ValidationService validation;
    private final AppProperties properties;

    public VocabularyService(StoreClient store, ValidationService validation, AppProperties properties) {
        this.store = store;
        this.validation = validation;
        this.properties = properties;
    }

    public record CreatedVersion(VersionRow version, List<ReferenceChecker.Warning> warnings) {
    }

    public record SearchResult(String name, int version, String status, boolean latest) {
    }

    public VocabularyRow requireVocabulary(String name) {
        return store.findVocabulary(name).orElseThrow(() -> Problems.vocabularyNotFound(name));
    }

    public VersionRow requireVersion(String name, int version) {
        requireVocabulary(name);
        return store.findVersion(name, version)
                .orElseThrow(() -> Problems.versionNotFound(name, String.valueOf(version)));
    }

    public Page<VocabularyRow> list(StoreClient.VocabFilter filter, int page, int pageSize) {
        return store.listVocabularies(filter, page, pageSize);
    }

    public Page<VersionRow> listVersions(String name, String sort, int page, int pageSize) {
        requireVocabulary(name);
        return store.listVersions(name, sort, page, pageSize);
    }

    public CreatedVersion createVocabulary(String name, String description, String changelog, byte[] content,
                                           String createdBy) {
        // D15, D37: a duplicate name is 409, checked before validation (D51).
        if (store.findVocabularyIgnoreCase(name).isPresent()) {
            throw Problems.conflict("Vocabulary with name '" + name + "' already exists.");
        }
        String baseIri = properties.getContentBase() + "/content/" + name + "/versions/1";
        List<ReferenceChecker.Warning> warnings = validation.validateOrThrow(content, baseIri, name,
                properties.getContentBase());
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String requestId = UUID.randomUUID().toString();
        store.insertVocabularyConditional(name, createdBy, now, description, changelog,
                new String(content, StandardCharsets.UTF_8), sha256(content), requestId);
        Optional<VocabularyRow> readBack = store.findVocabularyIgnoreCase(name);
        if (readBack.isEmpty()) {
            throw Problems.storeUnavailable();
        }
        if (!requestId.equals(readBack.get().lastRequestId())) {
            // D43: two overlapping creates of the same name give one 201 and one 409.
            throw Problems.conflict("Vocabulary with name '" + name + "' already exists.");
        }
        VersionRow version = new VersionRow(Sparql.versionIri(name, 1), name, 1, description, changelog, "ACTIVE",
                createdBy, now, now, sha256(content), requestId);
        return new CreatedVersion(version, warnings);
    }

    public CreatedVersion createVersion(String name, String description, String changelog, byte[] content,
                                        String createdBy) {
        VocabularyRow vocab = requireVocabulary(name);
        VersionRow latest = store.findVersion(name, vocab.latestVersion())
                .orElseThrow(() -> Problems.versionNotFound(name, String.valueOf(vocab.latestVersion())));
        // D46, D194: the identical-version check, after the 404 and field checks, before validation.
        if (sha256(content).equals(latest.contentSha256()) && description.equals(latest.description())) {
            throw Problems.conflict("Version " + vocab.latestVersion() + " of vocabulary '" + name
                    + "' already has this content and description.");
        }
        String baseIri = properties.getContentBase() + "/content/" + name + "/versions/"
                + (vocab.latestVersion() + 1);
        List<ReferenceChecker.Warning> warnings = validation.validateOrThrow(content, baseIri, name,
                properties.getContentBase());
        String contentText = new String(content, StandardCharsets.UTF_8);
        String sha = sha256(content);
        String requestId = UUID.randomUUID().toString();
        int expected = vocab.latestVersion();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
            int newVersion = expected + 1;
            store.insertVersionConditional(name, expected, newVersion, createdBy, now, description, changelog,
                    contentText, sha, requestId);
            Optional<VersionRow> readBack = store.findVersion(name, newVersion);
            if (readBack.isPresent() && requestId.equals(readBack.get().requestId())) {
                return new CreatedVersion(readBack.get(), warnings);
            }
            if (attempt < MAX_ATTEMPTS - 1) {
                sleep(backoff(attempt));
                expected = store.findVocabulary(name).map(VocabularyRow::latestVersion).orElse(expected);
            }
        }
        // D82: after the retries the request fails as D44.
        throw Problems.storeUnavailable();
    }

    public VocabularyRow patchVocabularyStatus(String name, String newStatus) {
        VocabularyRow vocab = requireVocabulary(name);
        if (vocab.status().equals(newStatus)) {
            throw Problems.conflict("Vocabulary is already in status " + newStatus);
        }
        String requestId = UUID.randomUUID().toString();
        String expected = vocab.status();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
            store.updateVocabularyStatusConditional(name, expected, newStatus, now, requestId);
            Optional<VocabularyRow> readBack = store.findVocabulary(name);
            if (readBack.isPresent() && newStatus.equals(readBack.get().status())) {
                if (requestId.equals(readBack.get().lastRequestId())) {
                    return readBack.get();
                }
                // D43: two identical overlapping PATCH requests give 200 and then 409.
                throw Problems.conflict("Vocabulary is already in status " + newStatus);
            }
            if (attempt < MAX_ATTEMPTS - 1) {
                sleep(backoff(attempt));
                expected = store.findVocabulary(name).map(VocabularyRow::status).orElse(expected);
                if (newStatus.equals(expected)) {
                    throw Problems.conflict("Vocabulary is already in status " + newStatus);
                }
            }
        }
        throw Problems.storeUnavailable();
    }

    public VersionRow patchVersionStatus(String name, int version, String newStatus) {
        requireVocabulary(name);
        VersionRow versionRow = store.findVersion(name, version)
                .orElseThrow(() -> Problems.versionNotFound(name, String.valueOf(version)));
        if (versionRow.status().equals(newStatus)) {
            throw Problems.conflict("Vocabulary version is already in status " + newStatus);
        }
        String requestId = UUID.randomUUID().toString();
        String expected = versionRow.status();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
            store.updateVersionStatusConditional(name, version, expected, newStatus, now, requestId);
            Optional<VersionRow> readBack = store.findVersion(name, version);
            if (readBack.isPresent() && newStatus.equals(readBack.get().status())) {
                if (requestId.equals(readBack.get().requestId())) {
                    return readBack.get();
                }
                throw Problems.conflict("Vocabulary version is already in status " + newStatus);
            }
            if (attempt < MAX_ATTEMPTS - 1) {
                sleep(backoff(attempt));
                expected = store.findVersion(name, version).map(VersionRow::status).orElse(expected);
                if (newStatus.equals(expected)) {
                    throw Problems.conflict("Vocabulary version is already in status " + newStatus);
                }
            }
        }
        throw Problems.storeUnavailable();
    }

    /** The internal search of D38: request order, missing references left out, repeats collapsed. */
    public List<SearchResult> search(List<NameVersion> refs, Map<String, Integer> latestRequests) {
        // Collapse repeated references at their first position (D38).
        List<NameVersion> unique = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (NameVersion ref : refs) {
            String key = ref.version() <= 0 ? "L:" + ref.name() : "V:" + ref.name() + ":" + ref.version();
            if (!seen.containsKey(key)) {
                seen.put(key, Boolean.TRUE);
                unique.add(ref);
            }
        }
        List<String> names = unique.stream().map(NameVersion::name).distinct().toList();
        Map<String, VocabularyRow> vocabs = new LinkedHashMap<>();
        for (VocabularyRow row : store.vocabulariesByNames(names)) {
            vocabs.put(row.name(), row);
        }
        List<NameVersion> explicit = unique.stream().filter(r -> r.version() > 0).toList();
        Map<String, VersionRow> versions = new LinkedHashMap<>();
        for (VersionRow row : store.versionsByRefs(explicit)) {
            versions.put(row.name() + ":" + row.version(), row);
        }
        List<SearchResult> results = new ArrayList<>();
        for (NameVersion ref : unique) {
            VocabularyRow vocab = vocabs.get(ref.name());
            if (vocab == null) {
                continue;
            }
            if (ref.version() <= 0) {
                // latest=true: the latest version number and the vocabulary status (D25, D38).
                results.add(new SearchResult(ref.name(), vocab.latestVersion(), vocab.status(), true));
            } else {
                VersionRow version = versions.get(ref.name() + ":" + ref.version());
                if (version == null) {
                    continue;
                }
                results.add(new SearchResult(ref.name(), version.version(), version.status(), false));
            }
        }
        return results;
    }

    public record Content(byte[] bytes, String filename) {
    }

    public Content content(String name, Integer version) {
        VocabularyRow vocab = requireVocabulary(name);
        String versionIri;
        String filename;
        if (version == null) {
            versionIri = vocab.latestVersionIri();
            filename = name + ".ttl";
        } else {
            VersionRow row = store.findVersion(name, version)
                    .orElseThrow(() -> Problems.versionNotFound(name, String.valueOf(version)));
            versionIri = row.iri();
            filename = name + "-v" + version + ".ttl";
        }
        String text = store.content(versionIri).orElseThrow(Problems::internalError);
        return new Content(text.getBytes(StandardCharsets.UTF_8), filename);
    }

    public String contentBase() {
        return properties.getContentBase();
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long backoff(int attempt) {
        long base = BACKOFF_MS[Math.min(attempt, BACKOFF_MS.length - 1)];
        // D157: up to 50 % random jitter.
        return base + (long) (base * 0.5 * Math.random());
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
