import { appConfig } from './config';
import { getAccessToken, login } from './auth';
import type { Problem } from './problems';

export class ApiError extends Error {
  status: number;
  problem: Problem;

  constructor(status: number, problem: Problem) {
    super(problem.detail ?? problem.title ?? `HTTP ${status}`);
    this.status = status;
    this.problem = problem;
  }
}

let unauthorizedHandler: () => Promise<void> | void = () => login();

export function setUnauthorizedHandler(handler: () => Promise<void> | void): void {
  unauthorizedHandler = handler;
}

export interface ValidationWarning {
  code?: string;
  description?: string;
  location?: string;
}

export interface Vocabulary {
  href: string;
  contentHref: string;
  name: string;
  version: number;
  description: string;
  status: 'ACTIVE' | 'DEPRECATED';
  createdBy: string;
  creationDate: string;
  lastUpdateDate: string;
}

export interface VocabularyVersion {
  href: string;
  contentHref: string;
  latestVersionHref: string;
  name: string;
  version: number;
  description: string;
  changelog: string;
  status: 'ACTIVE' | 'DEPRECATED';
  createdBy: string;
  creationDate: string;
  lastUpdateDate: string;
}

export interface VersionCreated extends VocabularyVersion {
  validationWarnings: ValidationWarning[];
}

export interface ExternalVocabulary {
  href: string;
  name: string;
  namespaceUri: string;
  aliasUris: string[];
  sourceUri?: string;
  description?: string;
  createdBy: string;
  creationDate: string;
}

export interface PageResponse<T> {
  page: number;
  totalPages: number;
  total: number;
  pageSize: number;
  self?: string;
  first?: string;
  prev?: string;
  next?: string;
  last?: string;
  items: T[];
}

export interface SearchResponse<T> {
  page: number;
  totalPages: number;
  total: number;
  pageSize: number;
  items: T[];
}

async function parseProblem(response: Response): Promise<Problem> {
  try {
    const body = (await response.json()) as Problem;
    if (body && typeof body === 'object') {
      return body;
    }
  } catch {
    // fall through
  }
  return {
    type: 'urn:problem-type:belgif:internalServerError',
    title: response.statusText || 'Error',
    status: response.status,
    detail: `HTTP ${response.status}`,
  };
}

async function rawFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers ?? {});
  const token = await getAccessToken();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  const response = await fetch(`${appConfig.apiBase}${path}`, { ...init, headers });
  if (!response.ok) {
    const problem = await parseProblem(response);
    if (response.status === 401) {
      await unauthorizedHandler();
    }
    throw new ApiError(response.status, problem);
  }
  return response;
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await rawFetch(path, init);
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export interface ListVocabularyParams {
  name?: string;
  status?: string;
  creationDate?: string;
  lastUpdated?: string;
  sort?: string;
  page?: number;
  pageSize?: number;
}

function queryString(params: Record<string, string | number | undefined | null>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value));
    }
  }
  const text = search.toString();
  return text ? `?${text}` : '';
}

export function listVocabularies(params: ListVocabularyParams): Promise<PageResponse<Vocabulary>> {
  return request<PageResponse<Vocabulary>>(`/vocabularies${queryString({ ...params })}`);
}

export function getVocabulary(name: string): Promise<Vocabulary> {
  return request<Vocabulary>(`/vocabularies/${encodeURIComponent(name)}`);
}

export function patchVocabularyStatus(
  name: string,
  status: 'ACTIVE' | 'DEPRECATED',
): Promise<Vocabulary> {
  return request<Vocabulary>(`/vocabularies/${encodeURIComponent(name)}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ status }),
  });
}

export function listVersions(
  name: string,
  params: { page?: number; pageSize?: number; sort?: string } = {},
): Promise<PageResponse<VocabularyVersion>> {
  return request<PageResponse<VocabularyVersion>>(
    `/vocabularies/${encodeURIComponent(name)}/versions${queryString({ ...params })}`,
  );
}

export function getVersion(name: string, version: number): Promise<VocabularyVersion> {
  return request<VocabularyVersion>(
    `/vocabularies/${encodeURIComponent(name)}/versions/${encodeURIComponent(String(version))}`,
  );
}

export function createVocabulary(form: FormData): Promise<VersionCreated> {
  return request<VersionCreated>('/vocabularies', { method: 'POST', body: form });
}

export function createVersion(name: string, form: FormData): Promise<VersionCreated> {
  return request<VersionCreated>(`/vocabularies/${encodeURIComponent(name)}/versions`, {
    method: 'POST',
    body: form,
  });
}

export async function downloadVocabularyContent(name: string, version?: number): Promise<Blob> {
  const path =
    version === undefined
      ? `/content/${encodeURIComponent(name)}`
      : `/content/${encodeURIComponent(name)}/versions/${encodeURIComponent(String(version))}`;
  const response = await rawFetch(path, { headers: { Accept: 'text/turtle' } });
  return response.blob();
}

export function listExternalVocabularies(
  params: { page?: number; pageSize?: number } = {},
): Promise<PageResponse<ExternalVocabulary>> {
  return request<PageResponse<ExternalVocabulary>>(
    `/external-vocabularies${queryString({ ...params })}`,
  );
}

export function getExternalVocabulary(name: string): Promise<ExternalVocabulary> {
  return request<ExternalVocabulary>(`/external-vocabularies/${encodeURIComponent(name)}`);
}

export function createExternalVocabulary(form: FormData): Promise<ExternalVocabulary> {
  return request<ExternalVocabulary>('/external-vocabularies', { method: 'POST', body: form });
}

export function deleteExternalVocabulary(name: string): Promise<void> {
  return request<void>(`/external-vocabularies/${encodeURIComponent(name)}`, { method: 'DELETE' });
}

export async function downloadExternalVocabularyContent(name: string): Promise<Blob> {
  const response = await rawFetch(`/external-vocabularies/${encodeURIComponent(name)}/content`, {
    headers: { Accept: 'text/turtle' },
  });
  return response.blob();
}

export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
