package eu.europa.ec.simpl.vocabularymanager.service;

import eu.europa.ec.simpl.vocabularymanager.domain.Models;
import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.domain.Status;
import eu.europa.ec.simpl.vocabularymanager.domain.TimeProvider;
import eu.europa.ec.simpl.vocabularymanager.domain.VersionRow;
import eu.europa.ec.simpl.vocabularymanager.domain.VocabularyRow;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.store.InternalRepository;
import eu.europa.ec.simpl.vocabularymanager.store.ReferenceRepository;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationModels;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationService;
import eu.europa.ec.simpl.vocabularymanager.web.QuerySupport;
import eu.europa.ec.simpl.vocabularymanager.web.RequestSupport;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

@Service
public class VocabularyService {
    private static final long[] BACKOFF_MS = {50, 100, 200, 400, 800};

    private final InternalRepository repository;
    private final ValidationService validationService;
    private final RequestSupport requestSupport;
    private final TimeProvider timeProvider;
    private final Random random = new Random();

    public VocabularyService(
            InternalRepository repository,
            ValidationService validationService,
            RequestSupport requestSupport,
            TimeProvider timeProvider) {
        this.repository = repository;
        this.validationService = validationService;
        this.requestSupport = requestSupport;
        this.timeProvider = timeProvider;
    }

    public Models.CollectionPage<Models.VocabularyCategory> listVocabularies(
            Map<String, Object> params, QuerySupport.ParsedQuery parsedQuery, int requestedPage, int pageSize) {
        String name = (String) params.get("name");
        String status = (String) params.get("status");
        RequestSupport.DateFilter creation = (RequestSupport.DateFilter) params.get("creationDate");
        RequestSupport.DateFilter lastUpdated = (RequestSupport.DateFilter) params.get("lastUpdated");
        String sort = (String) params.getOrDefault("sort", "name");
        InternalRepository.VocabularyFilter filter = new InternalRepository.VocabularyFilter(
                name == null ? null : name.toLowerCase(Locale.ROOT),
                status == null ? null : Status.parse(status),
                creation == null ? null : creation.start(),
                creation == null ? null : creation.end(),
                creation == null ? null : creation.exact(),
                lastUpdated == null ? null : lastUpdated.start(),
                lastUpdated == null ? null : lastUpdated.end(),
                lastUpdated == null ? null : lastUpdated.exact());
        List<VocabularyRow> rows = repository.listVocabularies(filter, sort, requestedPage, pageSize);
        long total = repository.countVocabularies(filter);
        List<Models.VocabularyCategory> items = new ArrayList<>();
        for (VocabularyRow row : rows) {
            items.add(toCategory(row));
        }
        PageResult<Models.VocabularyCategory> page = new PageResult<>(items, total, requestedPage, pageSize);
        Map<String, Object> links =
                requestSupport.pagingLinks("/vocabularies", parsedQuery, page, requestedPage, pageSize);
        return new Models.CollectionPage<>(
                requestedPage,
                page.totalPages(),
                total,
                pageSize,
                (String) links.get("self"),
                (String) links.get("first"),
                (String) links.get("prev"),
                (String) links.get("next"),
                (String) links.get("last"),
                items);
    }

    public Models.VocabularyCategory getVocabulary(String name) {
        VocabularyRow row = repository
                .findVocabulary(name)
                .orElseThrow(() -> ProblemException.notFound(
                        "Vocabulary with name '" + name + "' was not found.", "path", "vocabularyName"));
        return toCategory(row);
    }

    public Models.VocabularyVersionMetadataResponse createVocabulary(
            String name, String description, String changelog, byte[] content, String creator) {
        MDC.put("vocabularyName", name);
        String nameLower = name.toLowerCase(Locale.ROOT);
        if (repository.existsNameIgnoreCase(nameLower)) {
            throw ProblemException.conflict("Vocabulary with name '" + name + "' already exists.");
        }
        String baseIri = validationServiceBase(name, 1);
        ValidationModels.ValidationOutcome outcome = validationService.validateInternal(content, baseIri, name);
        if (outcome.hasErrors()) {
            throw validationProblem(outcome);
        }
        String now = timeProvider.nowString();
        String hash = sha256(content);
        String contentBase64 = Base64.getEncoder().encodeToString(content);
        String creationId = UUID.randomUUID().toString();
        repository.createVocabulary(
                name, nameLower, description, changelog, creator, now, contentBase64, hash, creationId);
        if (!repository.creationSucceeded(name, creationId)) {
            throw ProblemException.conflict("Vocabulary with name '" + name + "' already exists.");
        }
        List<Models.VocabularyValidationWarning> warnings = toWarnings(outcome.warnings());
        MDC.put("version", "1");
        return new Models.VocabularyVersionMetadataResponse(
                requestSupport.versionHref(name, 1),
                requestSupport.contentHref(name, 1),
                requestSupport.versionHref(name, 1),
                name,
                1,
                description,
                changelog,
                "ACTIVE",
                creator,
                now,
                now,
                warnings);
    }

    public Models.VocabularyVersionMetadataResponse createVersion(
            String name, String description, String changelog, byte[] content, String creator) {
        MDC.put("vocabularyName", name);
        VocabularyRow initial = findVocabularyOrThrow(name);
        VersionRow latest = repository
                .findLatestVersion(name)
                .orElseThrow(() -> ProblemException.notFound(
                        "Version " + initial.latestVersion() + " of vocabulary '" + name + "' was not found.",
                        "path",
                        "version"));
        String hash = sha256(content);
        if (hash.equals(latest.contentHash()) && description.equals(latest.description())) {
            throw ProblemException.conflict("Version "
                    + latest.version()
                    + " of vocabulary '"
                    + name
                    + "' already has this content and description.");
        }
        int validationVersion = initial.latestVersion() + 1;
        String baseIri = validationServiceBase(name, validationVersion);
        ValidationModels.ValidationOutcome outcome = validationService.validateInternal(content, baseIri, name);
        if (outcome.hasErrors()) {
            throw validationProblem(outcome);
        }
        String contentBase64 = Base64.getEncoder().encodeToString(content);
        List<Models.VocabularyValidationWarning> warnings = toWarnings(outcome.warnings());
        for (int attempt = 0; attempt < 6; attempt++) {
            VocabularyRow current = repository
                    .findVocabulary(name)
                    .orElseThrow(() -> ProblemException.notFound(
                            "Vocabulary with name '" + name + "' was not found.", "path", "vocabularyName"));
            int expectedLatest = current.latestVersion();
            int newVersion = expectedLatest + 1;
            String now = timeProvider.nowString();
            String cutoff = cutoff();
            String writeId = UUID.randomUUID().toString();
            InternalRepository.NewVersionData data = new InternalRepository.NewVersionData(
                    name,
                    newVersion,
                    expectedLatest,
                    description,
                    changelog,
                    creator,
                    now,
                    contentBase64,
                    hash,
                    writeId);
            repository.createVersion(data, cutoff);
            if (repository.versionWriteSucceeded(name, newVersion, writeId)) {
                MDC.put("version", String.valueOf(newVersion));
                return new Models.VocabularyVersionMetadataResponse(
                        requestSupport.versionHref(name, newVersion),
                        requestSupport.contentHref(name, newVersion),
                        requestSupport.versionHref(name, newVersion),
                        name,
                        newVersion,
                        description,
                        changelog,
                        "ACTIVE",
                        creator,
                        now,
                        now,
                        warnings);
            }
            if (attempt < BACKOFF_MS.length) {
                backoff(attempt);
            }
        }
        throw ProblemException.storeUnavailable();
    }

    public Models.VocabularyCategory updateVocabularyStatus(String name, String targetStatus) {
        MDC.put("vocabularyName", name);
        for (int attempt = 0; attempt < 6; attempt++) {
            VocabularyRow current = findVocabularyOrThrow(name);
            if (targetStatus.equals(current.status())) {
                throw ProblemException.conflict("Vocabulary is already in status " + targetStatus);
            }
            String now = timeProvider.nowString();
            String receiptId = UUID.randomUUID().toString();
            repository.updateVocabularyStatusConditional(
                    name, current.status(), targetStatus, now, receiptId, cutoff());
            if (repository.receiptExists(receiptId)) {
                return new Models.VocabularyCategory(
                        requestSupport.vocabularyHref(name),
                        requestSupport.contentHref(name, null),
                        name,
                        current.latestVersion(),
                        current.description(),
                        targetStatus,
                        current.createdBy(),
                        current.creationDate(),
                        now);
            }
            if (attempt < BACKOFF_MS.length) {
                backoff(attempt);
            }
        }
        throw ProblemException.storeUnavailable();
    }

    public Models.VocabularyMetadata updateVersionStatus(String name, int version, String targetStatus) {
        MDC.put("vocabularyName", name);
        MDC.put("version", String.valueOf(version));
        for (int attempt = 0; attempt < 6; attempt++) {
            VocabularyRow vocabulary = findVocabularyOrThrow(name);
            VersionRow current = findVersionOrThrow(name, version);
            if (targetStatus.equals(current.status())) {
                throw ProblemException.conflict("Vocabulary version is already in status " + targetStatus);
            }
            String now = timeProvider.nowString();
            String receiptId = UUID.randomUUID().toString();
            repository.updateVersionStatusConditional(
                    name, version, current.status(), targetStatus, now, receiptId, cutoff());
            if (repository.receiptExists(receiptId)) {
                return new Models.VocabularyMetadata(
                        requestSupport.versionHref(name, version),
                        requestSupport.contentHref(name, version),
                        requestSupport.versionHref(name, vocabulary.latestVersion()),
                        name,
                        version,
                        current.description(),
                        current.changelog(),
                        targetStatus,
                        current.createdBy(),
                        current.creationDate(),
                        now);
            }
            if (attempt < BACKOFF_MS.length) {
                backoff(attempt);
            }
        }
        throw ProblemException.storeUnavailable();
    }

    public Models.CollectionPage<Models.VocabularyMetadata> listVersions(
            String name, String sort, int page, int pageSize, QuerySupport.ParsedQuery parsedQuery) {
        MDC.put("vocabularyName", name);
        VocabularyRow vocabulary = findVocabularyOrThrow(name);
        PageResult<VersionRow> result =
                repository.pageVersions(name, vocabulary.latestVersion(), vocabulary.status(), sort, page, pageSize);
        List<Models.VocabularyMetadata> items = new ArrayList<>();
        for (VersionRow row : result.items()) {
            items.add(toVersion(row, row.latestVersion() == 0 ? vocabulary.latestVersion() : row.latestVersion()));
        }
        Map<String, Object> links = requestSupport.pagingLinks(
                "/vocabularies/" + name + "/versions",
                parsedQuery,
                new PageResult<>(items, result.total(), page, pageSize),
                page,
                pageSize);
        return new Models.CollectionPage<>(
                page,
                result.totalPages(),
                result.total(),
                pageSize,
                (String) links.get("self"),
                (String) links.get("first"),
                (String) links.get("prev"),
                (String) links.get("next"),
                (String) links.get("last"),
                items);
    }

    public Models.VocabularyMetadata getVersion(String name, int version) {
        MDC.put("vocabularyName", name);
        MDC.put("version", String.valueOf(version));
        Optional<VersionRow> row = repository.findVersion(name, version);
        if (row.isEmpty()) {
            if (repository.findVocabulary(name).isEmpty()) {
                throw ProblemException.notFound(
                        "Vocabulary with name '" + name + "' was not found.", "path", "vocabularyName");
            }
            throw ProblemException.notFound(
                    "Version " + version + " of vocabulary '" + name + "' was not found.", "path", "version");
        }
        return toVersion(row.get(), row.get().latestVersion());
    }

    public byte[] getContent(String name, Integer version) {
        MDC.put("vocabularyName", name);
        if (version != null) MDC.put("version", String.valueOf(version));
        Optional<String> content = repository.findContentBase64(name, version);
        if (content.isPresent()) {
            return Base64.getDecoder().decode(content.get());
        }
        VocabularyRow vocabulary = repository.findVocabulary(name).orElse(null);
        if (vocabulary == null) {
            throw ProblemException.notFound(
                    "Vocabulary with name '" + name + "' was not found.", "path", "vocabularyName");
        }
        int resolved = version == null ? vocabulary.latestVersion() : version;
        throw ProblemException.notFound(
                "Version " + resolved + " of vocabulary '" + name + "' was not found.", "path", "version");
    }

    public Models.CollectionPage<Models.VocabularySearchItem> search(List<SearchRef> refs) {
        LinkedHashMap<ReferenceRepository.InternalKey, SearchRef> unique = new LinkedHashMap<>();
        for (SearchRef ref : refs) {
            unique.putIfAbsent(new ReferenceRepository.InternalKey(ref.name(), ref.version()), ref);
        }
        Map<ReferenceRepository.InternalKey, InternalRepository.SearchRow> found =
                repository.search(new ArrayList<>(unique.keySet()));
        List<Models.VocabularySearchItem> items = new ArrayList<>();
        for (Map.Entry<ReferenceRepository.InternalKey, SearchRef> entry : unique.entrySet()) {
            ReferenceRepository.InternalKey key = entry.getKey();
            InternalRepository.SearchRow row = found.get(key);
            if (row == null || row.vocabStatus() == null) continue;
            if (key.version() == null) {
                Integer latest = row.latestVersion();
                if (latest == null) continue;
                items.add(new Models.VocabularySearchItem(
                        requestSupport.versionHref(key.name(), latest),
                        requestSupport.contentHref(key.name(), latest),
                        key.name(),
                        latest,
                        row.vocabStatus(),
                        true));
            } else {
                if (row.versionStatus() == null) continue;
                items.add(new Models.VocabularySearchItem(
                        requestSupport.versionHref(key.name(), key.version()),
                        requestSupport.contentHref(key.name(), key.version()),
                        key.name(),
                        key.version(),
                        row.versionStatus(),
                        false));
            }
        }
        return new Models.CollectionPage<>(
                1, items.isEmpty() ? 0 : 1, items.size(), 100, null, null, null, null, null, items);
    }

    private Models.VocabularyCategory toCategory(VocabularyRow row) {
        return new Models.VocabularyCategory(
                requestSupport.vocabularyHref(row.name()),
                requestSupport.contentHref(row.name(), null),
                row.name(),
                row.latestVersion(),
                row.description(),
                row.status(),
                row.createdBy(),
                row.creationDate(),
                row.lastUpdateDate());
    }

    private Models.VocabularyMetadata toVersion(VersionRow row, int latestVersion) {
        return new Models.VocabularyMetadata(
                requestSupport.versionHref(row.name(), row.version()),
                requestSupport.contentHref(row.name(), row.version()),
                requestSupport.versionHref(row.name(), latestVersion),
                row.name(),
                row.version(),
                row.description(),
                row.changelog(),
                row.status(),
                row.createdBy(),
                row.creationDate(),
                row.lastUpdateDate());
    }

    private VocabularyRow findVocabularyOrThrow(String name) {
        return repository
                .findVocabulary(name)
                .orElseThrow(() -> ProblemException.notFound(
                        "Vocabulary with name '" + name + "' was not found.", "path", "vocabularyName"));
    }

    private VersionRow findVersionOrThrow(String name, int version) {
        return repository
                .findVersion(name, version)
                .orElseThrow(() -> ProblemException.notFound(
                        "Version " + version + " of vocabulary '" + name + "' was not found.", "path", "version"));
    }

    private ProblemException validationProblem(ValidationModels.ValidationOutcome outcome) {
        return ProblemException.validationProblem(
                validationService.errorIssues(outcome.errors()),
                validationService.isTruncated(outcome.errors().size()));
    }

    private List<Models.VocabularyValidationWarning> toWarnings(List<ValidationModels.ValidationWarning> warnings) {
        List<Models.VocabularyValidationWarning> result = new ArrayList<>();
        for (ValidationModels.ValidationWarning warning : warnings) {
            result.add(
                    new Models.VocabularyValidationWarning(warning.code(), warning.description(), warning.location()));
        }
        return result;
    }

    private String validationServiceBase(String name, int version) {
        return requestSupport.contentHref(name, version);
    }

    private String cutoff() {
        return timeProvider.now().minus(Duration.ofHours(1)).toString();
    }

    private void backoff(int attempt) {
        long base = BACKOFF_MS[attempt];
        long jitter = Math.round(base * 0.5 * random.nextDouble());
        try {
            Thread.sleep(base + jitter);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw ProblemException.storeUnavailable();
        }
    }

    public static String sha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record SearchRef(String name, Integer version) {}
}
