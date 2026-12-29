/** Form field rules of D37, D56 and D73. The API applies the same limits. */

export const NAME_PATTERN = /^[A-Z][a-zA-Z0-9]*$/;

/**
 * True when the value is a valid vocabulary name (D37). Used to check route
 * parameters before calling the API: an invalid path name is rejected by the
 * API with 400 (D49), so the UI shows its not-found text without a request.
 */
export function isValidVocabularyName(value: string): boolean {
  const trimmed = value.trim();
  return trimmed.length >= 3 && trimmed.length <= 64 && NAME_PATTERN.test(trimmed);
}

export function validateName(value: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) return 'Name is required.';
  if (trimmed.length < 3 || trimmed.length > 64) return 'Name must be 3 to 64 characters.';
  if (!NAME_PATTERN.test(trimmed)) {
    return 'Name must start with an upper-case letter and contain only letters and digits.';
  }
  return null;
}

/** Description and change log: required, 1 to 1000 characters after trimming (D37). */
export function validateRequiredText(value: string, label: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) return `${label} is required.`;
  if (trimmed.length > 1000) return `${label} must be 1 to 1000 characters.`;
  return null;
}

/** The external vocabulary description: optional, at most 1000 characters (D56, D148). */
export function validateOptionalText(value: string, label: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) return null;
  if (trimmed.length > 1000) return `${label} must be 1 to 1000 characters.`;
  return null;
}

/** namespaceUri, aliasUris and sourceUri must be absolute URIs with a scheme (D73). */
export function validateAbsoluteUri(value: string, label: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) return `${label} is required.`;
  try {
    new URL(trimmed);
    return null;
  } catch {
    return `${label} must be an absolute URI.`;
  }
}
