import { Parser } from 'n3';
import { FILE_TOO_LARGE_TEXT, SYNTAX_OK_TEXT } from '@/utils/errorTexts';

// The upload limit is 5 MB (5 242 880 bytes) on the vocabularyFile part (D15, D76).
export const MAX_FILE_SIZE = 5 * 1024 * 1024;

export interface SyntaxCheck {
  ok: boolean;
  message: string;
}

/** The client-side size check of D76. Returns the field error text or null. */
export function checkFileSize(size: number): string | null {
  return size > MAX_FILE_SIZE ? FILE_TOO_LARGE_TEXT : null;
}

/**
 * The browser syntax check of D13: the file is parsed with a Turtle parser library
 * and syntax errors are shown with line and, when the parser gives one, column.
 * The server check on submit stays authoritative (D200).
 */
export function checkTurtleSyntax(content: string): SyntaxCheck {
  try {
    const parser = new Parser({ format: 'Turtle' });
    parser.parse(content);
    return { ok: true, message: SYNTAX_OK_TEXT };
  } catch (error) {
    return { ok: false, message: syntaxErrorMessage(error) };
  }
}

function syntaxErrorMessage(error: unknown): string {
  const raw = error instanceof Error ? error.message : String(error);
  const line = /line (\d+)/i.exec(raw);
  const column = /column (\d+)/i.exec(raw);
  let message = 'Invalid Turtle syntax';
  if (line) message += ` on line ${line[1]}`;
  if (column) message += `, column ${column[1]}`;
  return `${message}.`;
}

export async function readFileText(file: File): Promise<string> {
  if (typeof file.text === 'function') return file.text();
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result ?? ''));
    reader.onerror = () => reject(reader.error);
    reader.readAsText(file);
  });
}
