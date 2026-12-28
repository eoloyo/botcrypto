package eu.simpl.vocabularymanager.security;

import java.util.Set;

public record AuthenticatedUser(String subject, String creator, Set<String> roles) {
  public static final String ADMIN = "GA_VOCABULARY_ADMIN";
  public static final String VIEWER = "GA_VOCABULARY_VIEWER";

  public boolean isAdmin() {
    return roles.contains(ADMIN);
  }

  public boolean hasAnyRole() {
    return isAdmin() || roles.contains(VIEWER);
  }
}
