package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.validation.UriValidator;
import java.util.ArrayList;
import java.util.List;

public final class PathValidation {
  private PathValidation() {}

  public static void vocabularyName(String value) {
    if (!UriValidator.isValidName(value)) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "path",
                  "vocabularyName",
                  "Path parameter 'vocabularyName' must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$.")));
    }
  }

  public static void externalName(String value) {
    if (!UriValidator.isValidName(value)) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "path",
                  "name",
                  "Path parameter 'name' must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$.")));
    }
  }

  public static void vocabularyAndVersion(String vocabularyName, String versionText) {
    List<Dtos.Issue> issues = new ArrayList<>();
    if (!UriValidator.isValidName(vocabularyName)) {
      issues.add(
          ProblemFactory.schemaIssue(
              "path",
              "vocabularyName",
              "Path parameter 'vocabularyName' must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$."));
    }
    if (UriValidator.parsePositiveInt(versionText) == null) {
      issues.add(
          ProblemFactory.schemaIssue(
              "path", "version", "Path parameter 'version' must be a positive 32-bit integer."));
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
  }

  public static void version(String name, String versionText) {
    if (!UriValidator.isValidName(name)) {
      vocabularyName(name);
    }
    if (UriValidator.parsePositiveInt(versionText) == null) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "path",
                  "version",
                  "Path parameter 'version' must be a positive 32-bit integer.")));
    }
  }
}
