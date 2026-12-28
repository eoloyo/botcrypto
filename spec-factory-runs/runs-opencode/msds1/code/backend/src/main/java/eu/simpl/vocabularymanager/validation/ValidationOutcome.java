package eu.simpl.vocabularymanager.validation;

import eu.simpl.vocabularymanager.api.Dtos;
import java.util.List;

public record ValidationOutcome(
    List<Dtos.Issue> errors,
    List<Dtos.ValidationWarning> warnings,
    boolean truncated,
    int totalErrors) {
  public boolean hasErrors() {
    return !errors.isEmpty();
  }
}
