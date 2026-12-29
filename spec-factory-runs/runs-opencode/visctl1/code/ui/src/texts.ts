// Decided UI texts (D18, D34, D35, D36, D60, D72, D90, D109, D114, D115).
import type { Problem } from './api'

export const TEXT = {
  notAuthorized: 'You are not authorized to perform this action.',
  genericError: 'Something went wrong. Retry later or contact support.',
  listLoadError: 'The vocabulary list could not be loaded.',
  listEmpty: 'No vocabularies found.',
  historyLoadError: 'The version history could not be loaded.',
  notFound: 'Vocabulary not found.',
  backToList: 'Back to vocabulary list',
  deprecatedVocabulary: 'This vocabulary is deprecated. Its use is discouraged.',
  deprecatedVersion: 'This version is deprecated.',
  statusChangeFailed404: 'Vocabulary not found. The status was not changed.',
  statusChangeFailed: 'The vocabulary status could not be updated.',
  fileTooLarge: 'The file is larger than 5 MB.',
  syntaxPassed: 'Syntax check passed.',
  externalListLoadError: 'The external vocabulary list could not be loaded.',
  externalListEmpty: 'No external vocabularies found.'
}

// The decided text for a problem answer. 500 and 503 also show the problem detail (D60, D114).
export function problemText(p: Problem): string {
  if (p.status === 403) return TEXT.notAuthorized
  if (p.status === 500 || p.status === 503) return TEXT.genericError
  return p.detail || p.title || TEXT.genericError
}

export function countErrors(n: number): string {
  return n === 1 ? '1 error found' : `${n} errors found`
}

export function countWarnings(n: number): string {
  return n === 1 ? '1 warning found' : `${n} warnings found`
}

// The decided text plus the problem detail where the decisions ask for both (D60, D114).
export function problemMessage(p: Problem): string {
  const text = problemText(p)
  if ((p.status === 500 || p.status === 503) && p.detail && p.detail !== text) return `${text} ${p.detail}`
  return text
}
