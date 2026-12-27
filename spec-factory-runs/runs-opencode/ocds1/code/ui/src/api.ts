import { ensureAccessToken, loginAndRedirect, refreshAccessToken } from './auth'
import type {
  CollectionPage,
  ExternalVocabulary,
  ListVocabularyParams,
  Problem,
  VocabularyCategory,
  VocabularyMetadata,
  VocabularyVersionMetadataResponse,
} from './types'

export class ApiError extends Error {
  status: number
  problem: Problem | null
  detail: string
  issues: Problem['issues']
  truncated: boolean

  constructor(status: number, problem: Problem | null, fallback: string) {
    const detail = problem?.detail || problem?.title || fallback
    super(detail)
    this.name = 'ApiError'
    this.status = status
    this.problem = problem
    this.detail = detail
    this.issues = problem?.issues
    this.truncated = problem?.truncated ?? false
  }
}

export function encodeQuery(params: Record<string, string | number | undefined | null>): string {
  const parts: string[] = []
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === null || value === '') continue
    parts.push(`${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
  }
  return parts.length > 0 ? `?${parts.join('&')}` : ''
}

async function parseProblem(response: Response): Promise<ApiError> {
  try {
    const problem = (await response.json()) as Problem
    return new ApiError(response.status, problem, response.statusText || `HTTP ${response.status}`)
  } catch {
    return new ApiError(response.status, null, response.statusText || `HTTP ${response.status}`)
  }
}

async function fetchWithAuth(
  path: string,
  init: RequestInit = {},
  retry = true,
): Promise<Response> {
  const token = await ensureAccessToken()
  const headers = new Headers(init.headers)
  headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(path, { ...init, headers })
  if (response.status === 401 && retry) {
    if (await refreshAccessToken()) {
      return fetchWithAuth(path, init, false)
    }
    await loginAndRedirect()
    throw new ApiError(401, null, 'Unauthorized')
  }
  return response
}

async function requestJson<T>(path: string, init: RequestInit = {}): Promise<T> {
  let response: Response
  try {
    response = await fetchWithAuth(path, init)
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ApiError(
      0,
      null,
      'The service could not be reached. Check your connection and retry.',
    )
  }
  if (!response.ok) throw await parseProblem(response)
  if (response.status === 204) return undefined as T
  const text = await response.text()
  if (!text) return undefined as T
  return JSON.parse(text) as T
}

async function fetchBlob(path: string): Promise<Blob> {
  let response: Response
  try {
    response = await fetchWithAuth(path)
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ApiError(
      0,
      null,
      'The service could not be reached. Check your connection and retry.',
    )
  }
  if (!response.ok) throw await parseProblem(response)
  return response.blob()
}

export function listVocabularies(
  params: ListVocabularyParams,
): Promise<CollectionPage<VocabularyCategory>> {
  const query = encodeQuery({
    page: params.page,
    pageSize: params.pageSize,
    sort: params.sort,
    name: params.name,
    status: params.status,
    creationDate: params.creationDate,
  })
  return requestJson<CollectionPage<VocabularyCategory>>(`/v1/vocabularies${query}`)
}

export function getVocabulary(name: string): Promise<VocabularyCategory> {
  return requestJson<VocabularyCategory>(`/v1/vocabularies/${encodeURIComponent(name)}`)
}

export function getVocabularyVersions(
  name: string,
  page: number,
  pageSize: number,
  sort?: string,
): Promise<CollectionPage<VocabularyMetadata>> {
  const query = encodeQuery({ page, pageSize, sort })
  return requestJson<CollectionPage<VocabularyMetadata>>(
    `/v1/vocabularies/${encodeURIComponent(name)}/versions${query}`,
  )
}

export function getVocabularyVersion(name: string, version: number): Promise<VocabularyMetadata> {
  return requestJson<VocabularyMetadata>(
    `/v1/vocabularies/${encodeURIComponent(name)}/versions/${version}`,
  )
}

export function createVocabulary(input: {
  name: string
  description: string
  file: File
}): Promise<VocabularyVersionMetadataResponse> {
  const form = new FormData()
  form.append('name', input.name)
  form.append('description', input.description)
  form.append('changelog', 'Initial version.')
  form.append('vocabularyFile', input.file, input.file.name)
  return requestJson<VocabularyVersionMetadataResponse>('/v1/vocabularies', {
    method: 'POST',
    body: form,
  })
}

export function createVocabularyVersion(
  name: string,
  input: { description: string; changelog: string; file: File },
): Promise<VocabularyVersionMetadataResponse> {
  const form = new FormData()
  form.append('description', input.description)
  form.append('changelog', input.changelog)
  form.append('vocabularyFile', input.file, input.file.name)
  return requestJson<VocabularyVersionMetadataResponse>(
    `/v1/vocabularies/${encodeURIComponent(name)}/versions`,
    { method: 'POST', body: form },
  )
}

export function updateVocabularyStatus(
  name: string,
  status: 'ACTIVE' | 'DEPRECATED',
): Promise<VocabularyCategory> {
  return requestJson<VocabularyCategory>(`/v1/vocabularies/${encodeURIComponent(name)}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ status }),
  })
}

export function getVocabularyContent(name: string): Promise<Blob> {
  return fetchBlob(`/v1/content/${encodeURIComponent(name)}`)
}

export function getVersionContent(name: string, version: number): Promise<Blob> {
  return fetchBlob(`/v1/content/${encodeURIComponent(name)}/versions/${version}`)
}

export function listExternalVocabularies(
  page: number,
  pageSize: number,
): Promise<CollectionPage<ExternalVocabulary>> {
  const query = encodeQuery({ page, pageSize })
  return requestJson<CollectionPage<ExternalVocabulary>>(`/v1/external-vocabularies${query}`)
}

export function registerExternalVocabulary(input: {
  name: string
  namespaceUri: string
  aliasUris: string[]
  description?: string
  file: File
}): Promise<ExternalVocabulary> {
  const form = new FormData()
  form.append('name', input.name)
  form.append('namespaceUri', input.namespaceUri)
  for (const alias of input.aliasUris) form.append('aliasUris', alias)
  if (input.description && input.description.trim()) {
    form.append('description', input.description.trim())
  }
  form.append('vocabularyFile', input.file, input.file.name)
  return requestJson<ExternalVocabulary>('/v1/external-vocabularies', {
    method: 'POST',
    body: form,
  })
}

export function deleteExternalVocabulary(name: string): Promise<void> {
  return requestJson<void>(`/v1/external-vocabularies/${encodeURIComponent(name)}`, {
    method: 'DELETE',
  })
}

export function getExternalVocabularyContent(name: string): Promise<Blob> {
  return fetchBlob(`/v1/external-vocabularies/${encodeURIComponent(name)}/content`)
}

export async function triggerDownload(blob: Blob, filename: string): Promise<void> {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
