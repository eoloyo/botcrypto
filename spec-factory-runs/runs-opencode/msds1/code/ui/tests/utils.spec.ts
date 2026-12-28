import { afterEach, describe, expect, it, vi } from 'vitest';
import { formatUtc } from '../src/dates';
import { checkTurtle } from '../src/turtle';
import {
  FILE_TOO_LARGE_TEXT,
  MAX_FILE_BYTES,
  checkUploadFile,
  focusField,
  isAbsoluteUri,
  normalizeKey,
  validateOptionalText,
  validateRequiredText,
  validateVocabularyName,
} from '../src/forms';
import { clearFlash, flash, setCreatedFlash, setSuccessFlash, setWarningsOnly } from '../src/flash';
import { appConfig, loadConfig } from '../src/config';

describe('dates', () => {
  it('formats UTC as YYYY-MM-DD HH:mm UTC', () => {
    expect(formatUtc('2026-11-23T14:05:00Z')).toBe('2026-11-23 14:05 UTC');
    expect(formatUtc('2026-01-02T03:04:05.123+02:00')).toBe('2026-01-02 01:04 UTC');
  });

  it('returns empty for missing and original for invalid input', () => {
    expect(formatUtc(null)).toBe('');
    expect(formatUtc(undefined)).toBe('');
    expect(formatUtc('not-a-date')).toBe('not-a-date');
  });
});

describe('forms', () => {
  it('validates vocabulary names', () => {
    expect(validateVocabularyName('')).toBe('Name is required.');
    expect(validateVocabularyName('  ')).toBe('Name is required.');
    expect(validateVocabularyName('Ab')).toBe(
      'Name must be 3 to 64 characters and start with an upper-case letter.',
    );
    expect(validateVocabularyName('lowerCase')).toBe(
      'Name must be 3 to 64 characters and start with an upper-case letter.',
    );
    expect(validateVocabularyName('A' + 'b'.repeat(64))).toBe(
      'Name must be 3 to 64 characters and start with an upper-case letter.',
    );
    expect(validateVocabularyName('ValidName1')).toBe('');
  });

  it('validates required and optional text', () => {
    expect(validateRequiredText('', 'Description')).toBe('Description is required.');
    expect(validateRequiredText('x'.repeat(1001), 'Description')).toBe(
      'Description must be at most 1000 characters.',
    );
    expect(validateRequiredText('ok', 'Description')).toBe('');
    expect(validateOptionalText('x'.repeat(1001), 'Description')).toBe(
      'Description must be at most 1000 characters.',
    );
    expect(validateOptionalText('', 'Description')).toBe('');
  });

  it('checks absolute URIs and normalizes trailing separators', () => {
    expect(isAbsoluteUri('https://example.org/ns#')).toBe(true);
    expect(isAbsoluteUri('urn:example:vocab')).toBe(true);
    expect(isAbsoluteUri('relative/path')).toBe(false);
    expect(isAbsoluteUri('https://example.org/a b')).toBe(false);
    expect(isAbsoluteUri('https://example.org/\u0001')).toBe(false);
    expect(isAbsoluteUri('')).toBe(false);
    expect(normalizeKey('https://example.org/ns#')).toBe('https://example.org/ns');
    expect(normalizeKey('https://example.org/ns/')).toBe('https://example.org/ns');
    expect(normalizeKey('https://example.org/ns')).toBe('https://example.org/ns');
  });

  it('checks upload size and syntax', async () => {
    const small = new File(['@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .'], 'ok.ttl');
    const ok = await checkUploadFile(small);
    expect(ok.fileError).toBe('');
    expect(ok.blocked).toBe(false);
    expect(ok.syntax?.ok).toBe(true);

    const invalid = new File(['this is not turtle @@@'], 'bad.ttl');
    const bad = await checkUploadFile(invalid);
    expect(bad.blocked).toBe(true);
    expect(bad.syntax?.ok).toBe(false);

    const large = new File([new Uint8Array(MAX_FILE_BYTES + 1)], 'large.ttl');
    const tooLarge = await checkUploadFile(large);
    expect(tooLarge.fileError).toBe(FILE_TOO_LARGE_TEXT);
    expect(tooLarge.blocked).toBe(true);
    expect(tooLarge.syntax).toBeNull();
  });

  it('focuses a field when it exists', () => {
    const input = document.createElement('input');
    input.id = 'field-x';
    document.body.appendChild(input);
    focusField('field-x');
    expect(document.activeElement).toBe(input);
    focusField('missing');
    input.remove();
  });
});

describe('turtle syntax check', () => {
  it('accepts valid Turtle with SPARQL prefixes and base', () => {
    expect(checkTurtle('PREFIX ex: <http://example.org/>\nex:a ex:b ex:c .').ok).toBe(true);
    expect(checkTurtle('<a> <b> <c> .', 'http://example.org/').ok).toBe(true);
  });

  it('reports a syntax error with line information', () => {
    const result = checkTurtle('@prefix ex: <http://example.org/> .\nex:a ex:b .');
    expect(result.ok).toBe(false);
    expect(result.message).toMatch(/^Syntax error on line \d+/);
  });
});

describe('flash state', () => {
  afterEach(() => clearFlash());

  it('sets success, created and warnings-only flashes', () => {
    setSuccessFlash('/vocabularies', 'Status changed.');
    expect(flash.success).toBe('Status changed.');
    expect(flash.path).toBe('/vocabularies');
    expect(flash.warnings).toEqual([]);

    setCreatedFlash('/vocabularies/A/versions/2', 'A', 2, [{ code: 'w' }]);
    expect(flash.success).toBe('Version 2 of A was created.');
    expect(flash.created).toBe(true);
    expect(flash.warnings).toEqual([{ code: 'w' }]);

    setWarningsOnly('/vocabularies/A', 'A', [{ code: 'x' }]);
    expect(flash.success).toBe('');
    expect(flash.warnings).toEqual([{ code: 'x' }]);
    expect(flash.created).toBe(false);

    clearFlash();
    expect(flash.path).toBe('');
    expect(flash.warnings).toEqual([]);
  });
});

describe('config', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('loads overrides from app-config.json and ignores failures', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({ ok: true, json: async () => ({ apiBase: '/v2' }) })),
    );
    await loadConfig();
    expect(appConfig.apiBase).toBe('/v2');
    appConfig.apiBase = '/v1';

    vi.stubGlobal(
      'fetch',
      vi.fn(async () => {
        throw new Error('offline');
      }),
    );
    await loadConfig();
    expect(appConfig.apiBase).toBe('/v1');
  });
});
