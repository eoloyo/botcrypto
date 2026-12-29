// Unit tests of the decided field rules and the browser syntax check (D13, D37, D56, D76).
import { describe, it, expect } from 'vitest'
import {
  nameError,
  descriptionError,
  changelogError,
  fileError,
  absoluteUriError,
  checkSize,
  checkSyntax,
  MAX_FILE_BYTES
} from './turtle'

describe('nameError (D37)', () => {
  it('rejects an empty name', () => {
    expect(nameError('')).toBe('Name is required.')
    expect(nameError('   ')).toBe('Name is required.')
  })
  it('rejects too short and too long names', () => {
    expect(nameError('Ab')).toBe('Name must be between 3 and 64 characters.')
    expect(nameError('A'.repeat(65))).toBe('Name must be between 3 and 64 characters.')
  })
  it('rejects names that do not match the pattern', () => {
    expect(nameError('abc')).toBe(
      'Name must start with an upper-case letter and contain only letters and digits.'
    )
    expect(nameError('Abc-Def')).toBe(
      'Name must start with an upper-case letter and contain only letters and digits.'
    )
    expect(nameError('Abc Def')).toBe(
      'Name must start with an upper-case letter and contain only letters and digits.'
    )
  })
  it('accepts a valid name', () => {
    expect(nameError('HealthcareVocabulary2')).toBeNull()
    expect(nameError('Abc')).toBeNull()
  })
})

describe('descriptionError (D37)', () => {
  it('requires a description by default', () => {
    expect(descriptionError('')).toBe('Description is required.')
    expect(descriptionError('  ')).toBe('Description is required.')
  })
  it('allows an empty optional description', () => {
    expect(descriptionError('', false)).toBeNull()
  })
  it('rejects more than 1000 characters after trimming', () => {
    expect(descriptionError('x'.repeat(1001))).toBe('Description must be at most 1000 characters.')
    expect(descriptionError('x'.repeat(1000))).toBeNull()
  })
})

describe('changelogError (D37)', () => {
  it('requires a change log', () => {
    expect(changelogError('')).toBe('Change log is required.')
  })
  it('rejects more than 1000 characters', () => {
    expect(changelogError('x'.repeat(1001))).toBe('Change log must be at most 1000 characters.')
    expect(changelogError('Initial version.')).toBeNull()
  })
})

describe('file rules (D15, D76)', () => {
  it('requires a file', () => {
    expect(fileError(null)).toBe('Vocabulary file is required.')
  })
  it('refuses a file over 5 MB with the decided text', () => {
    const big = new File([new Uint8Array(MAX_FILE_BYTES + 1)], 'big.ttl')
    expect(checkSize(big)).toBe('The file is larger than 5 MB.')
    expect(fileError(big)).toBe('The file is larger than 5 MB.')
  })
  it('accepts a file at the limit', () => {
    const ok = new File([new Uint8Array(MAX_FILE_BYTES)], 'ok.ttl')
    expect(checkSize(ok)).toBeNull()
  })
})

describe('absoluteUriError (D73)', () => {
  it('requires the namespace URI', () => {
    expect(absoluteUriError('', 'Namespace URI', true)).toBe('Namespace URI is required.')
  })
  it('rejects a relative URI', () => {
    expect(absoluteUriError('example.com/x', 'Namespace URI', true)).toBe(
      'Namespace URI must be an absolute URI.'
    )
  })
  it('accepts an absolute URI and an empty optional value', () => {
    expect(absoluteUriError('http://example.com/x#', 'Namespace URI', true)).toBeNull()
    expect(absoluteUriError('', 'Alias URIs', false)).toBeNull()
  })
})

describe('checkSyntax (D13)', () => {
  it('passes valid Turtle', async () => {
    const file = new File(['@prefix ex: <http://ex/> .\nex:a ex:b ex:c .'], 'ok.ttl')
    const result = await checkSyntax(file)
    expect(result.ok).toBe(true)
  })
  it('reports the line of a syntax error', async () => {
    const file = new File(['@prefix ex: <http://ex/> .\nex:a ex:b "unterminated'], 'bad.ttl')
    const result = await checkSyntax(file)
    expect(result.ok).toBe(false)
    expect(result.line).toBe(2)
  })
})
