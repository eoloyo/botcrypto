import { describe, expect, it } from 'vitest';
import {
  DETAILS_ERROR_TEXT,
  EXTERNAL_LIST_ERROR_TEXT,
  GENERIC_ERROR_TEXT,
  LIST_ERROR_TEXT,
  PROBLEM_TYPES,
  STATUS_CHANGE_ERROR_TEXT,
  STATUS_CHANGE_NOT_FOUND_TEXT,
  UNAUTHORIZED_TEXT,
  VOCABULARY_NOT_FOUND_TEXT,
  errorCountText,
  mapProblem,
  splitProblemType,
  warningCountText,
} from '../src/problems';

describe('splitProblemType', () => {
  it('splits a URN on colons and keeps the full type', () => {
    const type = PROBLEM_TYPES.conflict;
    expect(splitProblemType(type)).toEqual(['urn', 'problem-type', 'simpl', 'conflict']);
  });

  it('handles undefined and empty input', () => {
    expect(splitProblemType(undefined)).toEqual([]);
    expect(splitProblemType('')).toEqual([]);
  });
});

describe('mapProblem per problem type', () => {
  it('maps 401 to login redirect', () => {
    expect(mapProblem({ type: PROBLEM_TYPES.unauthorized, status: 401 })).toEqual({
      kind: 'login',
      text: '',
    });
  });

  it('maps 403 to the D18 unauthorized text', () => {
    const view = mapProblem({ type: PROBLEM_TYPES.forbidden, status: 403 });
    expect(view.kind).toBe('auth');
    expect(view.text).toBe(UNAUTHORIZED_TEXT);
    expect(UNAUTHORIZED_TEXT).toBe('You are not authorized to perform this action.');
  });

  it('maps 404 on status change to the decided text and keeps the server detail', () => {
    const view = mapProblem(
      { type: PROBLEM_TYPES.resourceNotFound, status: 404, detail: 'No vocabulary named X.' },
      'statusChange',
    );
    expect(view.text).toBe(STATUS_CHANGE_NOT_FOUND_TEXT);
    expect(view.detail).toBe('No vocabulary named X.');
    expect(STATUS_CHANGE_NOT_FOUND_TEXT).toBe('Vocabulary not found. The status was not changed.');
  });

  it('maps 404 in list, details and form to the D35 text', () => {
    for (const context of ['list', 'details', 'form'] as const) {
      const view = mapProblem({ type: PROBLEM_TYPES.resourceNotFound, status: 404 }, context);
      expect(view.text).toBe(VOCABULARY_NOT_FOUND_TEXT);
      expect(VOCABULARY_NOT_FOUND_TEXT).toBe('Vocabulary not found.');
    }
  });

  it('maps 404 in generic context to the server detail or fallback', () => {
    expect(
      mapProblem(
        { type: PROBLEM_TYPES.resourceNotFound, detail: 'External vocabulary was not found.' },
        'generic',
      ).text,
    ).toBe('External vocabulary was not found.');
    expect(mapProblem({ type: PROBLEM_TYPES.resourceNotFound }, 'generic').text).toBe(
      'Resource not found.',
    );
  });

  it('maps 400 with issues to a validation report', () => {
    const issues = [{ in: 'body', name: 'name', detail: 'Name is required.' }];
    const view = mapProblem(
      {
        type: PROBLEM_TYPES.badRequest,
        detail: 'The input message is incorrect',
        issues,
        truncated: true,
      },
      'form',
    );
    expect(view).toEqual({
      kind: 'report',
      text: 'The input message is incorrect',
      issues,
      truncated: true,
    });
  });

  it('maps 400 without issues to an alert', () => {
    expect(mapProblem({ type: PROBLEM_TYPES.badRequest, detail: 'Bad input' }).text).toBe(
      'Bad input',
    );
    expect(mapProblem({ type: PROBLEM_TYPES.badRequest }).text).toBe('Bad Request');
  });

  it('maps schemaViolation and invalidInput with and without issues', () => {
    const issues = [{ detail: 'bad' }];
    expect(mapProblem({ type: PROBLEM_TYPES.schemaViolation, detail: 'Schema', issues }).kind).toBe(
      'report',
    );
    expect(mapProblem({ type: PROBLEM_TYPES.invalidInput, detail: 'Invalid', issues }).kind).toBe(
      'report',
    );
    expect(mapProblem({ type: PROBLEM_TYPES.schemaViolation }).text).toBe('Invalid input');
  });

  it('maps 409, 413, 415, 406, 405, 414 and 431 to their server detail', () => {
    for (const type of [
      PROBLEM_TYPES.conflict,
      PROBLEM_TYPES.payloadTooLarge,
      PROBLEM_TYPES.unsupportedMediaType,
      PROBLEM_TYPES.notAcceptable,
      PROBLEM_TYPES.methodNotAllowed,
      PROBLEM_TYPES.uriTooLong,
      PROBLEM_TYPES.headersTooLarge,
    ]) {
      expect(mapProblem({ type, detail: `detail-${type}` }).text).toBe(`detail-${type}`);
    }
    expect(mapProblem({ type: PROBLEM_TYPES.conflict, title: 'Conflict' }).text).toBe('Conflict');
  });

  it('maps 500 and 503 per context with the D60 generic text and detail', () => {
    for (const type of [PROBLEM_TYPES.internalServerError, PROBLEM_TYPES.serviceUnavailable]) {
      const list = mapProblem({ type, detail: 'store down' }, 'list');
      expect(list.text).toBe(LIST_ERROR_TEXT);
      expect(list.detail).toBe('store down');
      expect(mapProblem({ type }, 'details').text).toBe(DETAILS_ERROR_TEXT);
      expect(mapProblem({ type }, 'statusChange').text).toBe(
        `${STATUS_CHANGE_ERROR_TEXT} ${GENERIC_ERROR_TEXT}`,
      );
      expect(mapProblem({ type }, 'externalList').text).toBe(EXTERNAL_LIST_ERROR_TEXT);
      expect(mapProblem({ type }, 'generic').text).toBe(GENERIC_ERROR_TEXT);
    }
    expect(GENERIC_ERROR_TEXT).toBe('Something went wrong. Retry later or contact support.');
  });

  it('falls back to generic text for unknown or missing problems', () => {
    expect(mapProblem(null)).toEqual({ kind: 'alert', text: GENERIC_ERROR_TEXT });
    expect(mapProblem({ type: 'urn:problem-type:other', title: 'Other' }).text).toBe('Other');
    expect(mapProblem({ type: 'urn:problem-type:other' }).text).toBe(GENERIC_ERROR_TEXT);
  });
});

describe('count texts', () => {
  it('uses singular and plural forms', () => {
    expect(errorCountText(1)).toBe('1 error found');
    expect(errorCountText(3)).toBe('3 errors found');
    expect(warningCountText(1)).toBe('1 warning found');
    expect(warningCountText(2)).toBe('2 warnings found');
  });
});
