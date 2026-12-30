import { describe, expect, it } from 'vitest';
import { FILE_TOO_LARGE_TEXT, SYNTAX_OK_TEXT } from '@/utils/errorTexts';
import { MAX_FILE_SIZE, checkFileSize, checkTurtleSyntax } from '@/utils/turtle';
import { INVALID_TURTLE, VALID_TURTLE } from './helpers';

describe('checkFileSize (D15, D76)', () => {
  it('accepts a file at the 5 MB limit and refuses one byte more', () => {
    expect(MAX_FILE_SIZE).toBe(5242880);
    expect(checkFileSize(MAX_FILE_SIZE)).toBeNull();
    expect(checkFileSize(MAX_FILE_SIZE + 1)).toBe(FILE_TOO_LARGE_TEXT);
    expect(FILE_TOO_LARGE_TEXT).toBe('The file is larger than 5 MB.');
  });
});

describe('checkTurtleSyntax (D13, D60)', () => {
  it('accepts valid Turtle with the decided message', () => {
    const result = checkTurtleSyntax(VALID_TURTLE);
    expect(result.ok).toBe(true);
    expect(result.message).toBe(SYNTAX_OK_TEXT);
    expect(SYNTAX_OK_TEXT).toBe('Syntax check passed.');
  });

  it('reports the line of a syntax error', () => {
    const result = checkTurtleSyntax(INVALID_TURTLE);
    expect(result.ok).toBe(false);
    expect(result.message).toContain('Invalid Turtle syntax');
    expect(result.message).toContain('line 3');
  });

  it('leaves an empty file to the server validation (D70: S6)', () => {
    expect(checkTurtleSyntax('').ok).toBe(true);
  });
});
