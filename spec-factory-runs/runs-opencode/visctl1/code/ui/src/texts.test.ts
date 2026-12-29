// Unit tests of the decided UI texts and their problem mapping (D18, D60, D90, D109, D114).
import { describe, it, expect } from 'vitest'
import { TEXT, problemText, problemMessage, countErrors, countWarnings } from './texts'
import { formatDate, statusLabel } from './api'

describe('problemText', () => {
  it('maps 403 to the decided not-authorized text (D18)', () => {
    expect(problemText({ status: 403, detail: 'Forbidden' })).toBe(TEXT.notAuthorized)
  })
  it('maps 500 and 503 to the generic text (D60)', () => {
    expect(problemText({ status: 500, detail: 'boom' })).toBe(TEXT.genericError)
    expect(problemText({ status: 503, detail: 'down' })).toBe(TEXT.genericError)
  })
  it('shows the problem detail for other statuses (D161)', () => {
    expect(problemText({ status: 409, detail: "Vocabulary with name 'X' already exists." })).toBe(
      "Vocabulary with name 'X' already exists."
    )
  })
})

describe('problemMessage', () => {
  it('adds the detail after the generic text for 500 and 503 (D60, D114)', () => {
    expect(problemMessage({ status: 503, detail: 'The vocabulary store is not available. Retry later.' })).toBe(
      'Something went wrong. Retry later or contact support. The vocabulary store is not available. Retry later.'
    )
  })
  it('keeps the detail alone for a 409', () => {
    expect(problemMessage({ status: 409, detail: 'conflict' })).toBe('conflict')
  })
})

describe('counts (D109)', () => {
  it('sings one error and one warning', () => {
    expect(countErrors(1)).toBe('1 error found')
    expect(countWarnings(1)).toBe('1 warning found')
  })
  it('pluralizes', () => {
    expect(countErrors(3)).toBe('3 errors found')
    expect(countWarnings(2)).toBe('2 warnings found')
  })
})

describe('formatDate (D60)', () => {
  it('shows UTC as YYYY-MM-DD HH:mm UTC', () => {
    expect(formatDate('2024-03-01T13:05:00Z')).toBe('2024-03-01 13:05 UTC')
    expect(formatDate('2024-03-01T13:05:00+02:00')).toBe('2024-03-01 11:05 UTC')
  })
  it('handles a missing value', () => {
    expect(formatDate(undefined)).toBe('')
  })
})

describe('statusLabel (D6)', () => {
  it('maps the stored values to the UI labels', () => {
    expect(statusLabel('ACTIVE')).toBe('Active')
    expect(statusLabel('DEPRECATED')).toBe('Deprecated')
  })
})
