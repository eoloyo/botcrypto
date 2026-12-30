/**
 * Same-origin API client. Every call goes under /v1 (the nginx proxy of the UI
 * forwards it to the backend, D126) and carries the Keycloak access token as a
 * Bearer token (D17). Error answers are RFC 9457 problem+json bodies.
 */

export interface ProblemIssue {
  type?: string;
  title?: string;
  detail?: string;
  in?: string;
  name?: string;
  value?: unknown;
  location?: string;
}

export interface Problem {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  issues?: ProblemIssue[];
}

export class ApiError extends Error {
  readonly status: number;
  readonly problem: Problem | null;

  constructor(status: number, problem: Problem | null) {
    super(problem?.detail ?? problem?.title ?? `The request failed with status ${status}.`);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }

  get issues(): ProblemIssue[] {
    return this.problem?.issues ?? [];
  }

  get detail(): string | null {
    return this.problem?.detail ?? null;
  }
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
  query?: Record<string, string | number | undefined>;
  json?: unknown;
  formData?: FormData;
  accept?: string;
  responseType?: 'json' | 'text';
}

export interface DownloadedFile {
  blob: Blob;
  filename: string | null;
}

type TokenProvider = () => Promise<string | null>;

const API_BASE = '/v1';

let tokenProvider: TokenProvider = () => Promise.resolve(null);
let unauthorizedHandler: () => void = () => {};

export function configureApiClient(options: {
  tokenProvider?: TokenProvider;
  onUnauthorized?: () => void;
}): void {
  if (options.tokenProvider) tokenProvider = options.tokenProvider;
  if (options.onUnauthorized) unauthorizedHandler = options.onUnauthorized;
}

function buildUrl(path: string, query?: Record<string, string | number | undefined>): string {
  const url = `${API_BASE}${path}`;
  if (!query) return url;
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === '') continue;
    params.append(key, String(value));
  }
  const search = params.toString();
  return search ? `${url}?${search}` : url;
}

async function requestHeaders(accept: string): Promise<Record<string, string>> {
  const headers: Record<string, string> = { Accept: accept };
  const token = await tokenProvider();
  if (token) headers.Authorization = `Bearer ${token}`;
  return headers;
}

async function parseProblem(response: Response): Promise<Problem | null> {
  try {
    const body: unknown = await response.json();
    if (body && typeof body === 'object') return body as Problem;
    return null;
  } catch {
    return null;
  }
}

async function throwForError(response: Response): Promise<never> {
  if (response.status === 401) unauthorizedHandler();
  throw new ApiError(response.status, await parseProblem(response));
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers = await requestHeaders(options.accept ?? 'application/json');
  let body: BodyInit | undefined;
  if (options.formData) {
    body = options.formData;
  } else if (options.json !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.json);
  }
  const response = await fetch(buildUrl(path, options.query), {
    method: options.method ?? 'GET',
    headers,
    body,
  });
  if (!response.ok) return throwForError(response);
  if (response.status === 204) return undefined as T;
  if (options.responseType === 'text') return (await response.text()) as T;
  return (await response.json()) as T;
}

export async function apiDownload(path: string): Promise<DownloadedFile> {
  const headers = await requestHeaders('text/turtle');
  const response = await fetch(buildUrl(path), { method: 'GET', headers });
  if (!response.ok) return throwForError(response);
  const disposition = response.headers.get('Content-Disposition');
  return { blob: await response.blob(), filename: parseFilename(disposition) };
}

function parseFilename(disposition: string | null): string | null {
  if (!disposition) return null;
  const match = /filename="?([^";]+)"?/.exec(disposition);
  return match?.[1] ?? null;
}
