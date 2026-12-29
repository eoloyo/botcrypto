// Browser syntax check of a chosen vocabulary file (D13, D60, D76).
// Uses the N3 Turtle parser; the server check on submit stays authoritative.
import { Parser } from 'n3'

export const MAX_FILE_BYTES = 5 * 1024 * 1024

export interface SyntaxResult {
  ok: boolean
  line?: number
  column?: number
  message?: string
}

export function checkSize(file: File): string | null {
  if (file.size > MAX_FILE_BYTES) return 'The file is larger than 5 MB.'
  return null
}

async function readText(file: File): Promise<string> {
  // file.text() is missing in some test environments; FileReader works everywhere.
  if (typeof file.text === 'function') return file.text()
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error)
    reader.readAsText(file)
  })
}

export async function checkSyntax(file: File): Promise<SyntaxResult> {
  const text = await readText(file)
  const parser = new Parser()
  try {
    parser.parse(text)
    return { ok: true }
  } catch (e) {
    const message = e instanceof Error ? e.message : String(e)
    const lineMatch = /on line (\d+)/.exec(message)
    const colMatch = /column (\d+)/.exec(message)
    return {
      ok: false,
      line: lineMatch ? Number(lineMatch[1]) : undefined,
      column: colMatch ? Number(colMatch[1]) : undefined,
      message
    }
  }
}

// D37 field rules, shared by the create and update forms.
export const NAME_PATTERN = /^[A-Z][a-zA-Z0-9]*$/

export function nameError(name: string): string | null {
  const value = name.trim()
  if (!value) return 'Name is required.'
  if (value.length < 3 || value.length > 64) return 'Name must be between 3 and 64 characters.'
  if (!NAME_PATTERN.test(value)) return 'Name must start with an upper-case letter and contain only letters and digits.'
  return null
}

export function descriptionError(description: string, required = true): string | null {
  const value = description.trim()
  if (!value) return required ? 'Description is required.' : null
  if (value.length > 1000) return 'Description must be at most 1000 characters.'
  return null
}

export function changelogError(changelog: string): string | null {
  const value = changelog.trim()
  if (!value) return 'Change log is required.'
  if (value.length > 1000) return 'Change log must be at most 1000 characters.'
  return null
}

export function fileError(file: File | null): string | null {
  if (!file) return 'Vocabulary file is required.'
  return checkSize(file)
}

export function absoluteUriError(uri: string, label: string, required: boolean): string | null {
  const value = uri.trim()
  if (!value) return required ? `${label} is required.` : null
  try {
    const u = new URL(value)
    if (!u.protocol) return `${label} must be an absolute URI.`
  } catch {
    return `${label} must be an absolute URI.`
  }
  return null
}
