import { Parser } from 'n3';

export interface SyntaxCheck {
  ok: boolean;
  message: string;
  line?: number;
  column?: number;
}

export function checkTurtle(text: string, baseIRI?: string): SyntaxCheck {
  try {
    new Parser(baseIRI ? { baseIRI } : {}).parse(text);
    return { ok: true, message: 'Syntax check passed.' };
  } catch (error: unknown) {
    const err = error as { message?: string; context?: { line?: number } };
    const message = typeof err?.message === 'string' ? err.message : 'Turtle syntax error';
    const lineMatch = /line\s+(\d+)/i.exec(message);
    const columnMatch = /column\s+(\d+)/i.exec(message);
    const line = err?.context?.line ?? (lineMatch ? Number(lineMatch[1]) : undefined);
    const column = columnMatch ? Number(columnMatch[1]) : undefined;
    let textOut = 'Syntax error';
    if (line !== undefined) {
      textOut += ` on line ${line}`;
      if (column !== undefined) {
        textOut += `, column ${column}`;
      }
    }
    return { ok: false, message: textOut, line, column };
  }
}
