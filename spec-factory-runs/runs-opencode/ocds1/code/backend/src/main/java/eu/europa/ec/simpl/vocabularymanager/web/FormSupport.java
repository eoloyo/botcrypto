package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.store.ExternalRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class FormSupport {
    private static final String FILE_DETAIL =
            "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. Please upload a smaller Turtle file.";
    private static final String REQUEST_DETAIL = "The request body is larger than 6 MB.";

    private final RequestSupport requestSupport;
    private final VocabularyManagerProperties properties;

    public FormSupport(RequestSupport requestSupport, VocabularyManagerProperties properties) {
        this.requestSupport = requestSupport;
        this.properties = properties;
    }

    public record InternalForm(String name, String description, String changelog, byte[] content) {}

    public record ExternalForm(
            String name,
            String namespaceUri,
            List<String> aliasUris,
            String description,
            String sourceUri,
            byte[] content) {}

    public InternalForm validateInternalCreate(List<MultipartSupport.PartData> parts) {
        checkSizeAndCount(parts);
        Map<String, List<MultipartSupport.PartData>> grouped = group(parts);
        List<Map<String, Object>> issues = new ArrayList<>();
        addUnknown(issues, grouped.keySet(), Set.of("vocabularyFile", "name", "description", "changelog"));
        String name = singleText(grouped, "name", issues);
        String descriptionText = singleText(grouped, "description", issues);
        String changelogText = singleText(grouped, "changelog", issues);
        byte[] content = singleFile(grouped, "vocabularyFile", issues);
        validateName(name, grouped, issues);
        String description = validateRequiredText(descriptionText, "description", grouped, issues);
        String changelog = validateRequiredText(changelogText, "changelog", grouped, issues);
        throwIfIssues(issues);
        return new InternalForm(name, description, changelog, content);
    }

    public InternalForm validateInternalVersion(List<MultipartSupport.PartData> parts) {
        checkSizeAndCount(parts);
        Map<String, List<MultipartSupport.PartData>> grouped = group(parts);
        List<Map<String, Object>> issues = new ArrayList<>();
        addUnknown(issues, grouped.keySet(), Set.of("vocabularyFile", "description", "changelog"));
        String descriptionText = singleText(grouped, "description", issues);
        String changelogText = singleText(grouped, "changelog", issues);
        byte[] content = singleFile(grouped, "vocabularyFile", issues);
        String description = validateRequiredText(descriptionText, "description", grouped, issues);
        String changelog = validateRequiredText(changelogText, "changelog", grouped, issues);
        throwIfIssues(issues);
        return new InternalForm(null, description, changelog, content);
    }

    public ExternalForm validateExternal(List<MultipartSupport.PartData> parts) {
        checkSizeAndCount(parts);
        Map<String, List<MultipartSupport.PartData>> grouped = group(parts);
        List<Map<String, Object>> issues = new ArrayList<>();
        addUnknown(
                issues,
                grouped.keySet(),
                Set.of("vocabularyFile", "name", "namespaceUri", "aliasUris", "description", "sourceUri"));
        String name = singleText(grouped, "name", issues);
        String namespaceUri = singleText(grouped, "namespaceUri", issues);
        String descriptionText = singleText(grouped, "description", issues);
        String sourceUri = singleText(grouped, "sourceUri", issues);
        byte[] content = singleFile(grouped, "vocabularyFile", issues);
        validateName(name, grouped, issues);
        if (!isDuplicate(grouped, "namespaceUri")) {
            if (namespaceUri == null || namespaceUri.isBlank() || !requestSupport.isAbsoluteUri(namespaceUri)) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'namespaceUri' must be an absolute URI.",
                        "body",
                        "namespaceUri",
                        null));
            }
        }
        String description = null;
        if (!isDuplicate(grouped, "description") && descriptionText != null) {
            String trimmed = descriptionText.trim();
            if (trimmed.length() > 1000) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'description' must be at most 1000 characters.",
                        "body",
                        "description",
                        null));
            } else if (!trimmed.isEmpty()) {
                description = trimmed;
            }
        }
        if (!isDuplicate(grouped, "sourceUri") && sourceUri != null) {
            if (sourceUri.isBlank() || !requestSupport.isAbsoluteUri(sourceUri)) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'sourceUri' must be an absolute URI.",
                        "body",
                        "sourceUri",
                        null));
            }
        }
        List<String> aliases = new ArrayList<>();
        List<MultipartSupport.PartData> aliasParts = grouped.getOrDefault("aliasUris", List.of());
        if (aliasParts.size() > 20) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "At most 20 alias URIs are allowed.",
                    "body",
                    "aliasUris",
                    null));
        } else if (!aliasParts.isEmpty()) {
            boolean aliasIssue = false;
            Set<String> aliasKeys = new LinkedHashSet<>();
            String namespaceKey = namespaceUri == null ? null : ExternalRepository.normalizeKey(namespaceUri);
            for (MultipartSupport.PartData part : aliasParts) {
                String alias = part.text();
                aliases.add(alias);
                if (!requestSupport.isAbsoluteUri(alias)) {
                    aliasIssue = true;
                    continue;
                }
                String key = ExternalRepository.normalizeKey(alias);
                if (key.equals(namespaceKey) || !aliasKeys.add(key)) {
                    aliasIssue = true;
                }
            }
            if (aliasIssue) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "aliasUris must be absolute, unique URIs different from namespaceUri.",
                        "body",
                        "aliasUris",
                        null));
            }
        }
        throwIfIssues(issues);
        return new ExternalForm(name, namespaceUri, aliases, description, sourceUri, content);
    }

    private void checkSizeAndCount(List<MultipartSupport.PartData> parts) {
        long total = 0;
        for (MultipartSupport.PartData part : parts) {
            total += part.content().length;
        }
        if (total > properties.maxRequestBytes()) {
            throw ProblemException.payloadTooLarge(REQUEST_DETAIL, null);
        }
        for (MultipartSupport.PartData part : parts) {
            if ("vocabularyFile".equals(part.name()) && part.content().length > properties.maxFileBytes()) {
                throw ProblemException.payloadTooLarge(
                        FILE_DETAIL,
                        List.of(ProblemException.issue(
                                ProblemException.INPUT_INVALID, FILE_DETAIL, "body", "vocabularyFile", null)));
            }
        }
        if (parts.size() > 64) {
            throw ProblemException.inputValidation(List.of(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION, "The request has more than 64 parts.", "body", "body", null)));
        }
    }

    private Map<String, List<MultipartSupport.PartData>> group(List<MultipartSupport.PartData> parts) {
        Map<String, List<MultipartSupport.PartData>> grouped = new LinkedHashMap<>();
        for (MultipartSupport.PartData part : parts) {
            grouped.computeIfAbsent(part.name(), k -> new ArrayList<>()).add(part);
        }
        return grouped;
    }

    private void addUnknown(List<Map<String, Object>> issues, Set<String> names, Set<String> allowed) {
        for (String name : names) {
            if (!allowed.contains(name)) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION, "Unknown form field '" + name + "'.", "body", name, null));
            }
        }
    }

    private boolean isDuplicate(Map<String, List<MultipartSupport.PartData>> grouped, String name) {
        List<MultipartSupport.PartData> list = grouped.get(name);
        return list != null && list.size() > 1;
    }

    private String singleText(
            Map<String, List<MultipartSupport.PartData>> grouped, String name, List<Map<String, Object>> issues) {
        List<MultipartSupport.PartData> list = grouped.get(name);
        if (list == null) return null;
        if (list.size() > 1) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "Field '" + name + "' is given more than once.",
                    "body",
                    name,
                    null));
            return null;
        }
        return list.get(0).text();
    }

    private byte[] singleFile(
            Map<String, List<MultipartSupport.PartData>> grouped, String name, List<Map<String, Object>> issues) {
        List<MultipartSupport.PartData> list = grouped.get(name);
        if (list == null || list.isEmpty()) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION, "Field '" + name + "' is required.", "body", name, null));
            return null;
        }
        if (list.size() > 1) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "Field '" + name + "' is given more than once.",
                    "body",
                    name,
                    null));
            return null;
        }
        return list.get(0).content();
    }

    private void validateName(
            String name, Map<String, List<MultipartSupport.PartData>> grouped, List<Map<String, Object>> issues) {
        if (isDuplicate(grouped, "name")) return;
        if (name == null
                || name.length() < 3
                || name.length() > 64
                || !RequestSupport.NAME_PATTERN.matcher(name).matches()) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION, "Field 'name' is not valid.", "body", "name", null));
        }
    }

    private String validateRequiredText(
            String value,
            String field,
            Map<String, List<MultipartSupport.PartData>> grouped,
            List<Map<String, Object>> issues) {
        if (isDuplicate(grouped, field)) return null;
        if (value == null) {
            if (!grouped.containsKey(field)) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION, "Field '" + field + "' is required.", "body", field, null));
            } else {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION, "Field '" + field + "' is required.", "body", field, null));
            }
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 1000) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "Field '" + field + "' must be 1 to 1000 characters after trimming.",
                    "body",
                    field,
                    null));
            return null;
        }
        return trimmed;
    }

    private void throwIfIssues(List<Map<String, Object>> issues) {
        if (!issues.isEmpty()) {
            throw ProblemException.inputValidation(issues);
        }
    }
}
