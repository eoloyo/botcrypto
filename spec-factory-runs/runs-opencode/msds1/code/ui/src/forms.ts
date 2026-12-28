import { checkTurtle, type SyntaxCheck } from './turtle';

export const MAX_FILE_BYTES = 5242880;
export const FILE_TOO_LARGE_TEXT = 'The file is larger than 5 MB.';

export function validateVocabularyName(value: string): string {
  const trimmed = value.trim();
  if (!trimmed) {
    return 'Name is required.';
  }
  if (trimmed.length < 3 || trimmed.length > 64 || !/^[A-Z][a-zA-Z0-9]*$/.test(trimmed)) {
    return 'Name must be 3 to 64 characters and start with an upper-case letter.';
  }
  return '';
}

export function validateRequiredText(value: string, label: string): string {
  const trimmed = value.trim();
  if (!trimmed) {
    return `${label} is required.`;
  }
  if (trimmed.length > 1000) {
    return `${label} must be at most 1000 characters.`;
  }
  return '';
}

export function validateOptionalText(value: string, label: string): string {
  const trimmed = value.trim();
  if (trimmed.length > 1000) {
    return `${label} must be at most 1000 characters.`;
  }
  return '';
}

export interface FileCheckResult {
  fileError: string;
  blocked: boolean;
  syntax: SyntaxCheck | null;
}

export async function checkUploadFile(file: File, baseIRI?: string): Promise<FileCheckResult> {
  if (file.size > MAX_FILE_BYTES) {
    return { fileError: FILE_TOO_LARGE_TEXT, blocked: true, syntax: null };
  }
  const text = await file.text().catch(() => '');
  const syntax = checkTurtle(text, baseIRI);
  return { fileError: '', blocked: !syntax.ok, syntax };
}

export function focusField(id: string): void {
  const element = document.getElementById(id);
  if (element && typeof (element as HTMLElement).focus === 'function') {
    (element as HTMLElement).focus();
  }
}

export function isAbsoluteUri(value: string): boolean {
  const trimmed = value.trim();
  if (!/^[A-Za-z][A-Za-z0-9+.-]*:/.test(trimmed)) {
    return false;
  }
  for (const ch of trimmed) {
    const code = ch.charCodeAt(0);
    if (code <= 0x1f || code === 0x7f || /\s/.test(ch)) {
      return false;
    }
  }
  try {
    const parsed = new URL(trimmed);
    return !!parsed.protocol;
  } catch {
    return false;
  }
}

export function normalizeKey(value: string): string {
  return value.endsWith('#') || value.endsWith('/') ? value.slice(0, -1) : value;
}
