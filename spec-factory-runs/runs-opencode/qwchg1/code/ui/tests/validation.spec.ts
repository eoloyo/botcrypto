import { describe, expect, it } from 'vitest';
import {
  validateAbsoluteUri,
  validateName,
  validateOptionalText,
  validateRequiredText,
} from '@/utils/validation';

describe('validateName (D37)', () => {
  it('requires a name', () => {
    expect(validateName('')).toBe('Name is required.');
    expect(validateName('   ')).toBe('Name is required.');
  });

  it('enforces 3 to 64 characters', () => {
    expect(validateName('Ab')).toBe('Name must be 3 to 64 characters.');
    expect(validateName('A'.repeat(65))).toBe('Name must be 3 to 64 characters.');
    expect(validateName('Abc')).toBeNull();
    expect(validateName('A'.repeat(64))).toBeNull();
  });

  it('enforces the pattern ^[A-Z][a-zA-Z0-9]*$', () => {
    expect(validateName('health')).toBe(
      'Name must start with an upper-case letter and contain only letters and digits.',
    );
    expect(validateName('Health-Care')).toBe(
      'Name must start with an upper-case letter and contain only letters and digits.',
    );
    expect(validateName('Health2')).toBeNull();
  });
});

describe('validateRequiredText (D37)', () => {
  it('requires 1 to 1000 characters after trimming', () => {
    expect(validateRequiredText('', 'Description')).toBe('Description is required.');
    expect(validateRequiredText('  ', 'Change log')).toBe('Change log is required.');
    expect(validateRequiredText('x'.repeat(1001), 'Description')).toBe(
      'Description must be 1 to 1000 characters.',
    );
    expect(validateRequiredText('  ok  ', 'Description')).toBeNull();
  });
});

describe('validateOptionalText (D56, D148)', () => {
  it('treats a blank value as absent', () => {
    expect(validateOptionalText('', 'Description')).toBeNull();
    expect(validateOptionalText('   ', 'Description')).toBeNull();
    expect(validateOptionalText('x'.repeat(1001), 'Description')).toBe(
      'Description must be 1 to 1000 characters.',
    );
  });
});

describe('validateAbsoluteUri (D73)', () => {
  it('requires an absolute URI with a scheme', () => {
    expect(validateAbsoluteUri('', 'Namespace URI')).toBe('Namespace URI is required.');
    expect(validateAbsoluteUri('purl.org/dc', 'Namespace URI')).toBe(
      'Namespace URI must be an absolute URI.',
    );
    expect(validateAbsoluteUri('http://purl.org/dc/terms', 'Namespace URI')).toBeNull();
    expect(validateAbsoluteUri('urn:example:test', 'Namespace URI')).toBeNull();
  });
});
