import { apiDownload, apiRequest, type DownloadedFile } from './client';
import type {
  CollectionPage,
  ExternalVocabulary,
  Vocabulary,
  VocabularySearchItem,
  VocabularySearchItemRequest,
  VocabularyStatus,
  VocabularyVersion,
  VocabularyVersionCreated,
} from './types';

/** Paths exactly as in INTERFACES.md, relative to the /v1 API base. */

export interface VocabularyListQuery {
  name?: string;
  status?: VocabularyStatus;
  creationDate?: string;
  sort?: string;
  page: number;
  pageSize: number;
}

export function getVocabularies(query: VocabularyListQuery): Promise<CollectionPage<Vocabulary>> {
  return apiRequest('/vocabularies', { query: { ...query } });
}

export function getVocabulary(name: string): Promise<Vocabulary> {
  return apiRequest(`/vocabularies/${encodeURIComponent(name)}`);
}

export function getVocabularyVersions(
  name: string,
  page: number,
  pageSize: number,
): Promise<CollectionPage<VocabularyVersion>> {
  return apiRequest(`/vocabularies/${encodeURIComponent(name)}/versions`, {
    query: { page, pageSize },
  });
}

export function getVocabularyVersion(name: string, version: number): Promise<VocabularyVersion> {
  return apiRequest(`/vocabularies/${encodeURIComponent(name)}/versions/${version}`);
}

export function createVocabulary(formData: FormData): Promise<VocabularyVersionCreated> {
  return apiRequest('/vocabularies', { method: 'POST', formData });
}

export function createVocabularyVersion(
  name: string,
  formData: FormData,
): Promise<VocabularyVersionCreated> {
  return apiRequest(`/vocabularies/${encodeURIComponent(name)}/versions`, {
    method: 'POST',
    formData,
  });
}

export function updateVocabularyStatus(
  name: string,
  status: VocabularyStatus,
): Promise<Vocabulary> {
  return apiRequest(`/vocabularies/${encodeURIComponent(name)}`, {
    method: 'PATCH',
    json: { status },
  });
}

export function searchVocabularies(
  items: VocabularySearchItemRequest[],
): Promise<CollectionPage<VocabularySearchItem>> {
  return apiRequest('/vocabularies/searches', { method: 'POST', json: { items } });
}

export function getExternalVocabularies(
  page: number,
  pageSize: number,
): Promise<CollectionPage<ExternalVocabulary>> {
  return apiRequest('/external-vocabularies', { query: { page, pageSize } });
}

export function createExternalVocabulary(formData: FormData): Promise<ExternalVocabulary> {
  return apiRequest('/external-vocabularies', { method: 'POST', formData });
}

export function deleteExternalVocabulary(name: string): Promise<void> {
  return apiRequest(`/external-vocabularies/${encodeURIComponent(name)}`, { method: 'DELETE' });
}

export type ExternalSearchBody =
  | { namespaceUri: string }
  | { aliasUri: string }
  | { namespaceUris: string[] }
  | { aliasUris: string[] }
  | { namespaceUris: string[]; aliasUris: string[] };

export function searchExternalVocabularies(
  body: ExternalSearchBody,
): Promise<CollectionPage<ExternalVocabulary>> {
  return apiRequest('/external-vocabulary/searches', { method: 'POST', json: body });
}

export function downloadVocabularyContent(name: string): Promise<DownloadedFile> {
  return apiDownload(`/content/${encodeURIComponent(name)}`);
}

export function downloadVocabularyVersionContent(
  name: string,
  version: number,
): Promise<DownloadedFile> {
  return apiDownload(`/content/${encodeURIComponent(name)}/versions/${version}`);
}

export function downloadExternalVocabularyContent(name: string): Promise<DownloadedFile> {
  return apiDownload(`/external-vocabularies/${encodeURIComponent(name)}/content`);
}

/** The stored Turtle bytes of the latest version, used by the new version form (D33). */
export function getVocabularyContentText(name: string): Promise<string> {
  return apiRequest(`/content/${encodeURIComponent(name)}`, {
    accept: 'text/turtle',
    responseType: 'text',
  });
}
