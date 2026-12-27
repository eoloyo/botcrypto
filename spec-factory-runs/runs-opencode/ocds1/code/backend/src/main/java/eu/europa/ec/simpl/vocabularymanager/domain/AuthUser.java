package eu.europa.ec.simpl.vocabularymanager.domain;

import java.util.Set;

public record AuthUser(String subject, String email, String preferredUsername, Set<String> roles) {
    public String creator() {
        if (email != null && !email.isBlank()) return email;
        if (preferredUsername != null && !preferredUsername.isBlank()) return preferredUsername;
        return subject;
    }

    public boolean isAdmin() {
        return roles.contains("GA_VOCABULARY_ADMIN");
    }

    public boolean isViewer() {
        return roles.contains("GA_VOCABULARY_VIEWER");
    }

    public boolean hasAnyRole() {
        return isAdmin() || isViewer();
    }
}
