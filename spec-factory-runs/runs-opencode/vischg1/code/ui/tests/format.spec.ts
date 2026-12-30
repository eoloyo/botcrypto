import { describe, expect, it } from 'vitest';
import { formatDateTime, statusLabel } from '@/utils/format';

describe('formatDateTime', () => {
  it('shows UTC dates as YYYY-MM-DD HH:mm UTC (D60)', () => {
    expect(formatDateTime('2024-03-01T00:00:00Z')).toBe('2024-03-01 00:00 UTC');
    expect(formatDateTime('2026-11-18T09:27:33Z')).toBe('2026-11-18 09:27 UTC');
  });

  it('converts offsets to UTC', () => {
    expect(formatDateTime('2024-03-01T02:30:00+02:00')).toBe('2024-03-01 00:30 UTC');
  });

  it('returns an empty string for missing values and the input for invalid ones', () => {
    expect(formatDateTime(null)).toBe('');
    expect(formatDateTime(undefined)).toBe('');
    expect(formatDateTime('not-a-date')).toBe('not-a-date');
  });
});

describe('statusLabel', () => {
  it('uses the decided UI labels (D6)', () => {
    expect(statusLabel('ACTIVE')).toBe('Active');
    expect(statusLabel('DEPRECATED')).toBe('Deprecated');
    expect(statusLabel('OTHER')).toBe('OTHER');
  });
});
