package eu.simpl.vocabularymanager.validation;

import java.util.List;

public record ReferenceRequirements(
    List<InternalReference> internalReferences,
    List<ExternalReference> externalReferences,
    List<String> externalLookupKeys) {

  public record InternalReference(
      String name,
      Integer version,
      String versionText,
      boolean badVersion,
      PrefixDeclaration declaration) {}

  public record ExternalReference(String normalizedKey, PrefixDeclaration declaration) {}
}
