package eu.simpl.vocabularymanager.security;

import java.util.List;

/** One operation of the API with its role rule (decisions D16, D84). */
public record Operation(
        String operationId,
        List<String> segments,
        String method,
        Role role,
        RequestKind requestKind,
        ResponseKind responseKind) {

    public enum Role {
        PUBLIC,
        VIEWER,
        ADMIN
    }

    public enum RequestKind {
        NONE,
        JSON,
        MULTIPART
    }

    public enum ResponseKind {
        JSON,
        TURTLE,
        NONE
    }

    public boolean isUpload() {
        return operationId.equals("createVocabulary") || operationId.equals("createVocabularyVersion");
    }

    /** True when the template matches the given path segments. */
    public boolean matches(List<String> pathSegments) {
        if (segments.size() != pathSegments.size()) {
            return false;
        }
        for (int i = 0; i < segments.size(); i++) {
            String t = segments.get(i);
            if (t.startsWith("{")) {
                if (pathSegments.get(i).isEmpty()) {
                    return false;
                }
            } else if (!t.equals(pathSegments.get(i))) {
                return false;
            }
        }
        return true;
    }

    public int literalCount() {
        int n = 0;
        for (String s : segments) {
            if (!s.startsWith("{")) {
                n++;
            }
        }
        return n;
    }
}
