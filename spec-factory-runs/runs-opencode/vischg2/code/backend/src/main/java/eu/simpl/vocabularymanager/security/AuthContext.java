package eu.simpl.vocabularymanager.security;

import java.util.Set;

/** The authenticated caller: token subject for logs (D80), creator name for data (D27), roles. */
public record AuthContext(String subject, String createdBy, Set<String> roles) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}
