import { describe, expect, it } from 'vitest';
import {
  FORBIDDEN_TEXT,
  GENERIC_ERROR_TEXT,
  STATUS_CHANGE_ERROR_TEXT,
  STATUS_CHANGE_NOT_FOUND_TEXT,
  errorMessage,
  problemDetailMessage,
  statusChangeErrorMessage,
  withDetail,
  writeErrorMessage,
} from '@/utils/errorTexts';
import { apiError, makeIssue } from './helpers';

describe('decided texts', () => {
  it('holds the decided words (D18, D60, D72)', () => {
    expect(FORBIDDEN_TEXT).toBe('You are not authorized to perform this action.');
    expect(GENERIC_ERROR_TEXT).toBe('Something went wrong. Retry later or contact support.');
    expect(STATUS_CHANGE_NOT_FOUND_TEXT).toBe('Vocabulary not found. The status was not changed.');
    expect(STATUS_CHANGE_ERROR_TEXT).toBe('The vocabulary status could not be updated.');
  });
});

describe('withDetail (D114)', () => {
  it('joins the decided text and the problem detail', () => {
    expect(withDetail('Text.', 'detail')).toBe('Text. detail');
    expect(withDetail('Text.', null)).toBe('Text.');
  });
});

describe('errorMessage (D34, D35, D72)', () => {
  it('shows the load text with the problem detail', () => {
    expect(errorMessage(apiError(500, 'boom'), 'The list failed.')).toBe('The list failed. boom');
  });

  it('shows the forbidden text on a 403 (D18)', () => {
    expect(errorMessage(apiError(403, 'Forbidden'), 'The list failed.')).toBe(FORBIDDEN_TEXT);
  });

  it('falls back to the load text for non-API errors', () => {
    expect(errorMessage(new Error('network'), 'The list failed.')).toBe('The list failed.');
  });
});

describe('statusChangeErrorMessage (D72)', () => {
  it('maps 404 to the not-changed text with the detail', () => {
    expect(statusChangeErrorMessage(apiError(404, 'not here'))).toBe(
      'Vocabulary not found. The status was not changed. not here',
    );
  });

  it('maps 500 and 503 to the status text, the generic text and the detail', () => {
    for (const status of [500, 503]) {
      const message = statusChangeErrorMessage(apiError(status, 'boom'));
      expect(message).toContain('The vocabulary status could not be updated.');
      expect(message).toContain('Something went wrong. Retry later or contact support.');
      expect(message).toContain('boom');
    }
  });

  it('maps 403 to the forbidden text and other statuses to the detail (D161)', () => {
    expect(statusChangeErrorMessage(apiError(403, 'no'))).toBe(FORBIDDEN_TEXT);
    expect(statusChangeErrorMessage(apiError(409, 'conflict'))).toBe('conflict');
  });
});

describe('writeErrorMessage (D60, D161)', () => {
  it('maps 403, 500/503 and other statuses', () => {
    expect(writeErrorMessage(apiError(403, 'no'))).toBe(FORBIDDEN_TEXT);
    expect(writeErrorMessage(apiError(503, 'down'))).toBe(
      'Something went wrong. Retry later or contact support. down',
    );
    expect(writeErrorMessage(apiError(409, 'conflict'))).toBe('conflict');
  });
});

describe('problemDetailMessage', () => {
  it('lists the problem detail and the issue details', () => {
    const message = problemDetailMessage(
      apiError(400, 'Bad Request', [makeIssue({ detail: 'Issue one.' })]),
    );
    expect(message).toBe('Bad Request Issue one.');
  });

  it('shows the forbidden text on a 403', () => {
    expect(problemDetailMessage(apiError(403, 'no'))).toBe(FORBIDDEN_TEXT);
  });
});
