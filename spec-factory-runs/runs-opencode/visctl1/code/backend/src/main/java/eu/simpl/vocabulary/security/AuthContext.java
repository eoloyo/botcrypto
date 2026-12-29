package eu.simpl.vocabulary.security;

import java.util.Set;

/** The authenticated Governance Authority user of the current request. */
public record AuthContext(String subject, String createdBy, Set<String> roles) {

    public boolean isAdmin() {
        return roles.contains(Roles.ADMIN);
    }

    public boolean hasAnyRole() {
        return roles.contains(Roles.ADMIN) || roles.contains(Roles.VIEWER);
    }

    public static final class Roles {
        public static final String ADMIN = "GA_VOCABULARY_ADMIN";
        public static final String VIEWER = "GA_VOCABULARY_VIEWER";

        private Roles() {
        }
    }
}
