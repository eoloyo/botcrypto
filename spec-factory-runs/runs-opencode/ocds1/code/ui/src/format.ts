export const DEPRECATED_VOCABULARY_TEXT = 'This vocabulary is deprecated. Its use is discouraged.'
export const DEPRECATED_VERSION_TEXT = 'This version is deprecated.'

export function formatDateUtc(value: string | null | undefined): string {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const iso = date.toISOString()
  return `${iso.slice(0, 10)} ${iso.slice(11, 16)} UTC`
}

export function statusLabel(status: string): string {
  if (status === 'ACTIVE') return 'Active'
  if (status === 'DEPRECATED') return 'Deprecated'
  return status
}

export function countLabel(count: number, singular: string, plural: string): string {
  return `${count} ${count === 1 ? singular : plural}`
}
