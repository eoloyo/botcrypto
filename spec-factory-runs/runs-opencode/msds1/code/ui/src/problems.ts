export interface ProblemIssue {
  type?: string;
  title?: string;
  detail?: string;
  in?: string;
  name?: string;
  location?: string;
  value?: unknown;
}

export interface Problem {
  type?: string;
  href?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  issues?: ProblemIssue[];
  truncated?: boolean;
}

export type ProblemContext =
  'generic' | 'list' | 'details' | 'statusChange' | 'form' | 'externalList' | 'externalForm';

export interface ProblemView {
  kind: 'login' | 'report' | 'alert' | 'auth';
  text: string;
  detail?: string;
  issues?: ProblemIssue[];
  truncated?: boolean;
}

export const PROBLEM_TYPES = {
  badRequest: 'urn:problem-type:belgif:badRequest',
  schemaViolation: 'urn:problem-type:belgif:input-validation:schemaViolation',
  invalidInput: 'urn:problem-type:belgif:input-validation:invalidInput',
  resourceNotFound: 'urn:problem-type:belgif:resourceNotFound',
  internalServerError: 'urn:problem-type:belgif:internalServerError',
  serviceUnavailable: 'urn:problem-type:belgif:serviceUnavailable',
  unauthorized: 'urn:problem-type:simpl:unauthorized',
  forbidden: 'urn:problem-type:simpl:forbidden',
  conflict: 'urn:problem-type:simpl:conflict',
  payloadTooLarge: 'urn:problem-type:simpl:payloadTooLarge',
  unsupportedMediaType: 'urn:problem-type:simpl:unsupportedMediaType',
  notAcceptable: 'urn:problem-type:simpl:notAcceptable',
  methodNotAllowed: 'urn:problem-type:simpl:methodNotAllowed',
  uriTooLong: 'urn:problem-type:simpl:uriTooLong',
  headersTooLarge: 'urn:problem-type:simpl:headersTooLarge',
} as const;

export const UNAUTHORIZED_TEXT = 'You are not authorized to perform this action.';
export const GENERIC_ERROR_TEXT = 'Something went wrong. Retry later or contact support.';
export const LIST_ERROR_TEXT = 'The vocabulary list could not be loaded.';
export const DETAILS_ERROR_TEXT = 'The version history could not be loaded.';
export const STATUS_CHANGE_ERROR_TEXT = 'The vocabulary status could not be updated.';
export const STATUS_CHANGE_NOT_FOUND_TEXT = 'Vocabulary not found. The status was not changed.';
export const VOCABULARY_NOT_FOUND_TEXT = 'Vocabulary not found.';
export const EXTERNAL_LIST_ERROR_TEXT = 'The external vocabulary list could not be loaded.';

/** Splits a problem type URN on ':', keeping the full type as the key. */
export function splitProblemType(type: string | undefined): string[] {
  return (type ?? '').split(':').filter((part) => part.length > 0);
}

export function mapProblem(
  problem: Problem | null | undefined,
  context: ProblemContext = 'generic',
): ProblemView {
  if (!problem) {
    return { kind: 'alert', text: GENERIC_ERROR_TEXT };
  }
  const type = problem.type ?? '';
  const detail = problem.detail;
  if (type === PROBLEM_TYPES.unauthorized) {
    return { kind: 'login', text: '' };
  }
  if (type === PROBLEM_TYPES.forbidden) {
    return { kind: 'auth', text: UNAUTHORIZED_TEXT };
  }
  if (type === PROBLEM_TYPES.resourceNotFound) {
    if (context === 'statusChange') {
      return { kind: 'alert', text: STATUS_CHANGE_NOT_FOUND_TEXT, detail };
    }
    if (context === 'list' || context === 'details' || context === 'form') {
      return { kind: 'alert', text: VOCABULARY_NOT_FOUND_TEXT };
    }
    return { kind: 'alert', text: detail ?? 'Resource not found.' };
  }
  if (type === PROBLEM_TYPES.internalServerError || type === PROBLEM_TYPES.serviceUnavailable) {
    if (context === 'list') {
      return { kind: 'alert', text: LIST_ERROR_TEXT, detail };
    }
    if (context === 'details') {
      return { kind: 'alert', text: DETAILS_ERROR_TEXT, detail };
    }
    if (context === 'statusChange') {
      return {
        kind: 'alert',
        text: `${STATUS_CHANGE_ERROR_TEXT} ${GENERIC_ERROR_TEXT}`,
        detail,
      };
    }
    if (context === 'externalList') {
      return { kind: 'alert', text: EXTERNAL_LIST_ERROR_TEXT, detail };
    }
    return { kind: 'alert', text: GENERIC_ERROR_TEXT, detail };
  }
  if (type === PROBLEM_TYPES.badRequest) {
    if (problem.issues && problem.issues.length > 0) {
      return {
        kind: 'report',
        text: detail ?? 'The input message is incorrect',
        issues: problem.issues,
        truncated: problem.truncated,
      };
    }
    return { kind: 'alert', text: detail ?? 'Bad Request' };
  }
  if (type === PROBLEM_TYPES.schemaViolation || type === PROBLEM_TYPES.invalidInput) {
    if (problem.issues && problem.issues.length > 0) {
      return {
        kind: 'report',
        text: detail ?? '',
        issues: problem.issues,
        truncated: problem.truncated,
      };
    }
    return { kind: 'alert', text: detail ?? 'Invalid input' };
  }
  if (
    type === PROBLEM_TYPES.conflict ||
    type === PROBLEM_TYPES.payloadTooLarge ||
    type === PROBLEM_TYPES.unsupportedMediaType ||
    type === PROBLEM_TYPES.notAcceptable ||
    type === PROBLEM_TYPES.methodNotAllowed ||
    type === PROBLEM_TYPES.uriTooLong ||
    type === PROBLEM_TYPES.headersTooLarge
  ) {
    return {
      kind: 'alert',
      text: detail ?? problem.title ?? 'The request could not be completed.',
    };
  }
  return { kind: 'alert', text: detail ?? problem.title ?? GENERIC_ERROR_TEXT };
}

export function errorCountText(count: number): string {
  return count === 1 ? '1 error found' : `${count} errors found`;
}

export function warningCountText(count: number): string {
  return count === 1 ? '1 warning found' : `${count} warnings found`;
}
