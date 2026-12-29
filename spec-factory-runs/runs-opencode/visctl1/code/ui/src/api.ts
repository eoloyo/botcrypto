// The UI uses the same public API as any other client (MACH-04), same origin through the proxy.
import { getToken, login } from './auth'

export interface Issue { type?: string; detail?: string; in?: string; name?: string; location?: string }
export interface Problem {
  status: number
  type?: string
  title?: string
  detail?: string
  issues?: Issue[]
  truncated?: boolean
}
export interface Warning { code: string; description: string; location: string }

export class ApiError extends Error {
  problem: Problem
  constructor(problem: Problem) {
    super(problem.detail || problem.title || 'Error')
    this.problem = problem
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = getToken()
  if (!token) {
    await login()
    throw new ApiError({ status: 401, detail: 'Authentication is required.' })
  }
  const headers = new Headers(init.headers || {})
  headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch('/v1' + path, { ...init, headers })
  const contentType = response.headers.get('Content-Type') || ''
  if (!response.ok) {
    let problem: Problem = { status: response.status, detail: `Request failed with status ${response.status}` }
    if (contentType.includes('problem+json') || contentType.includes('json')) {
      try {
        problem = await response.json()
      } catch { /* keep the default */ }
    }
    if (response.status === 401) {
      // A user without a valid token is sent to the Keycloak login page (D18).
      sessionStorage.removeItem('vm.token')
      await login()
    }
    throw new ApiError(problem)
  }
  if (response.status === 204) return undefined as T
  if (contentType.includes('json')) return (await response.json()) as T
  return (await response.text()) as unknown as T
}

export const api = {
  get: <T>(path: string) => request<T>(path),
  postJson: <T>(path: string, body: unknown) =>
    request<T>(path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }),
  patchJson: <T>(path: string, body: unknown) =>
    request<T>(path, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }),
  postForm: <T>(path: string, form: FormData) => request<T>(path, { method: 'POST', body: form }),
  delete: (path: string) => request<void>(path, { method: 'DELETE' }),
  getBlob: async (path: string): Promise<Blob> => {
    const token = getToken()
    if (!token) { await login(); throw new ApiError({ status: 401 }) }
    const response = await fetch('/v1' + path, { headers: { Authorization: `Bearer ${token}` } })
    if (!response.ok) {
      let problem: Problem = { status: response.status }
      try { problem = await response.json() } catch { /* ignore */ }
      throw new ApiError(problem)
    }
    return await response.blob()
  },
  download: async (path: string, filename: string) => {
    const token = getToken()
    if (!token) { await login(); return }
    const response = await fetch('/v1' + path, { headers: { Authorization: `Bearer ${token}` } })
    if (!response.ok) {
      let problem: Problem = { status: response.status }
      try { problem = await response.json() } catch { /* ignore */ }
      throw new ApiError(problem)
    }
    const blob = await response.blob()
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = filename
    a.click()
    URL.revokeObjectURL(url)
  }
}

export function formatDate(value: string | undefined): string {
  // D60: dates shown in UTC as 'YYYY-MM-DD HH:mm UTC'.
  if (!value) return ''
  const d = new Date(value)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())} ${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())} UTC`
}

export function statusLabel(status: string): string {
  // D6: 'Active' shows ACTIVE, 'Deprecated' shows DEPRECATED.
  return status === 'ACTIVE' ? 'Active' : 'Deprecated'
}
