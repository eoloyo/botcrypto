import { describe, expect, it } from 'vitest'
import { DEPRECATED_VOCABULARY_TEXT, formatDateUtc, statusLabel } from '../src/format'

describe('format helpers', () => {
  it('formats timestamps in UTC with minutes', () => {
    expect(formatDateUtc('2026-01-02T03:04:05Z')).toBe('2026-01-02 03:04 UTC')
  })

  it('maps API status values to UI labels', () => {
    expect(statusLabel('ACTIVE')).toBe('Active')
    expect(statusLabel('DEPRECATED')).toBe('Deprecated')
  })

  it('keeps the decided deprecation text', () => {
    expect(DEPRECATED_VOCABULARY_TEXT).toBe(
      'This vocabulary is deprecated. Its use is discouraged.',
    )
  })
})
