import { ApiError } from '@/api/client';

// Decided UI texts (decisions D18, D34, D35, D36, D60, D72, D76, D209, D210).
export const FORBIDDEN_TEXT = 'You are not authorized to perform this action.';
export const GENERIC_ERROR_TEXT = 'Something went wrong. Retry later or contact support.';
export const LIST_LOAD_ERROR_TEXT = 'The vocabulary list could not be loaded.';
export const HISTORY_LOAD_ERROR_TEXT = 'The version history could not be loaded.';
export const VOCABULARY_NOT_FOUND_TEXT = 'Vocabulary not found.';
export const STATUS_CHANGE_NOT_FOUND_TEXT = 'Vocabulary not found. The status was not changed.';
export const STATUS_CHANGE_ERROR_TEXT = 'The vocabulary status could not be updated.';
export const FILE_TOO_LARGE_TEXT = 'The file is larger than 5 MB.';
export const SYNTAX_OK_TEXT = 'Syntax check passed.';
export const VOCABULARY_DEPRECATED_TEXT = 'This vocabulary is deprecated. Its use is discouraged.';
export const VERSION_DEPRECATED_TEXT = 'This version is deprecated.';
/** D213: the warning of the new version form of a DEPRECATED vocabulary. */
export const DEPRECATED_VOCABULARY_NEW_VERSION_TEXT =
  'This vocabulary is deprecated. Submitting makes it active again.';

/** The decided text followed by the problem detail, in one alert element (D114). */
export function withDetail(text: string, detail: string | null | undefined): string {
  return detail ? `${text} ${detail}` : text;
}

/**
 * Load errors: the view-specific decided text plus the problem detail (D34, D35,
 * D72). A 403 always shows the forbidden text (D18). A 401 never reaches this:
 * the API client sends the user to the login page first.
 */
export function errorMessage(error: unknown, loadText: string): string {
  if (error instanceof ApiError) {
    if (error.status === 403) return FORBIDDEN_TEXT;
    return withDetail(loadText, error.detail);
  }
  return loadText;
}

/** Failed status change texts (D72), one alert element with the problem detail (D114). */
export function statusChangeErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 403) return FORBIDDEN_TEXT;
    if (error.status === 404) return withDetail(STATUS_CHANGE_NOT_FOUND_TEXT, error.detail);
    if (error.status === 500 || error.status === 503) {
      return withDetail(`${STATUS_CHANGE_ERROR_TEXT} ${GENERIC_ERROR_TEXT}`, error.detail);
    }
    return error.detail ?? GENERIC_ERROR_TEXT;
  }
  return GENERIC_ERROR_TEXT;
}

/**
 * Write errors on forms and actions: a 403 shows the forbidden text (D18), a 500 or
 * 503 the generic text with the problem detail (D60), anything else the problem
 * detail as the API sends it (D161).
 */
export function writeErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 403) return FORBIDDEN_TEXT;
    if (error.status === 500 || error.status === 503) {
      return withDetail(GENERIC_ERROR_TEXT, error.detail);
    }
    return error.detail ?? GENERIC_ERROR_TEXT;
  }
  return GENERIC_ERROR_TEXT;
}

/** The problem detail plus the issue details, for search and download errors. */
export function problemDetailMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 403) return FORBIDDEN_TEXT;
    const parts: string[] = [];
    if (error.detail) parts.push(error.detail);
    for (const issue of error.issues) {
      if (issue.detail) parts.push(issue.detail);
    }
    if (parts.length > 0) return parts.join(' ');
    return GENERIC_ERROR_TEXT;
  }
  return GENERIC_ERROR_TEXT;
}
