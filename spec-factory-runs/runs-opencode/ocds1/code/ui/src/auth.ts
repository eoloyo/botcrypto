import { reactive } from 'vue'

const KEYCLOAK_URL = 'http://localhost:18193'
const REALM = 'simpl'
export const CLIENT_ID = 'vocabulary-manager-ui'
const TOKEN_ENDPOINT = `${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect/token`
const AUTH_ENDPOINT = `${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect/auth`

const ACCESS_TOKEN_KEY = 'vm_access_token'
const REFRESH_TOKEN_KEY = 'vm_refresh_token'
const EXPIRES_AT_KEY = 'vm_expires_at'
const VERIFIER_KEY = 'vm_code_verifier'
const STATE_KEY = 'vm_auth_state'
const TARGET_KEY = 'vm_auth_target'

export const authState = reactive({
  roles: [] as string[],
  authenticated: false,
})

interface TokenResponse {
  access_token: string
  refresh_token?: string
  expires_in?: number
}

function base64UrlEncode(bytes: Uint8Array): string {
  let binary = ''
  for (const byte of bytes) binary += String.fromCharCode(byte)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '')
}

function randomString(length = 48): string {
  const bytes = new Uint8Array(length)
  crypto.getRandomValues(bytes)
  return base64UrlEncode(bytes).slice(0, length)
}

async function codeChallenge(verifier: string): Promise<string> {
  const data = new TextEncoder().encode(verifier)
  const digest = await crypto.subtle.digest('SHA-256', data)
  return base64UrlEncode(new Uint8Array(digest))
}

function decodeJwtPayload(token: string): Record<string, unknown> | null {
  try {
    const part = token.split('.')[1]
    if (!part) return null
    const padded =
      part.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - (part.length % 4)) % 4)
    const json = decodeURIComponent(
      Array.from(atob(padded))
        .map((c) => '%' + c.charCodeAt(0).toString(16).padStart(2, '0'))
        .join(''),
    )
    return JSON.parse(json) as Record<string, unknown>
  } catch {
    return null
  }
}

function rolesFromToken(token: string): string[] {
  const payload = decodeJwtPayload(token)
  const realmAccess = payload?.realm_access as { roles?: unknown } | undefined
  if (realmAccess && Array.isArray(realmAccess.roles)) {
    return realmAccess.roles.filter((r): r is string => typeof r === 'string')
  }
  return []
}

export function hydrateAuth(): void {
  const token = sessionStorage.getItem(ACCESS_TOKEN_KEY)
  if (!token) {
    authState.roles = []
    authState.authenticated = false
    return
  }
  authState.roles = rolesFromToken(token)
  authState.authenticated = true
}

function saveTokens(tokens: TokenResponse): void {
  sessionStorage.setItem(ACCESS_TOKEN_KEY, tokens.access_token)
  if (tokens.refresh_token) {
    sessionStorage.setItem(REFRESH_TOKEN_KEY, tokens.refresh_token)
  }
  const expiresIn = typeof tokens.expires_in === 'number' ? tokens.expires_in : 300
  sessionStorage.setItem(EXPIRES_AT_KEY, String(Date.now() + expiresIn * 1000))
  hydrateAuth()
}

function clearTokens(): void {
  sessionStorage.removeItem(ACCESS_TOKEN_KEY)
  sessionStorage.removeItem(REFRESH_TOKEN_KEY)
  sessionStorage.removeItem(EXPIRES_AT_KEY)
  authState.roles = []
  authState.authenticated = false
}

export function isAdmin(): boolean {
  return authState.roles.includes('GA_VOCABULARY_ADMIN')
}

export function hasAnyRole(): boolean {
  return (
    authState.roles.includes('GA_VOCABULARY_ADMIN') ||
    authState.roles.includes('GA_VOCABULARY_VIEWER')
  )
}

export async function loginAndRedirect(): Promise<void> {
  const verifier = randomString(64)
  const challenge = await codeChallenge(verifier)
  const state = randomString(32)
  sessionStorage.setItem(VERIFIER_KEY, verifier)
  sessionStorage.setItem(STATE_KEY, state)
  const current = window.location.pathname + window.location.search + window.location.hash
  if (current && current !== '/' && !window.location.search.includes('code=')) {
    sessionStorage.setItem(TARGET_KEY, current)
  }
  const redirectUri = `${window.location.origin}/`
  const params = new URLSearchParams({
    client_id: CLIENT_ID,
    redirect_uri: redirectUri,
    response_type: 'code',
    scope: 'openid',
    state,
    code_challenge: challenge,
    code_challenge_method: 'S256',
  })
  window.location.assign(`${AUTH_ENDPOINT}?${params.toString()}`)
}

export async function refreshAccessToken(): Promise<boolean> {
  const refreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY)
  if (!refreshToken) return false
  const body = new URLSearchParams({
    grant_type: 'refresh_token',
    client_id: CLIENT_ID,
    refresh_token: refreshToken,
  })
  try {
    const response = await fetch(TOKEN_ENDPOINT, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: body.toString(),
    })
    if (!response.ok) return false
    const tokens = (await response.json()) as TokenResponse
    saveTokens(tokens)
    return true
  } catch {
    return false
  }
}

export async function ensureAccessToken(): Promise<string> {
  const token = sessionStorage.getItem(ACCESS_TOKEN_KEY)
  const expiresAt = Number(sessionStorage.getItem(EXPIRES_AT_KEY) ?? '0')
  if (token && Date.now() < expiresAt - 5000) return token
  if (token || sessionStorage.getItem(REFRESH_TOKEN_KEY)) {
    if (await refreshAccessToken()) {
      const refreshed = sessionStorage.getItem(ACCESS_TOKEN_KEY)
      if (refreshed) return refreshed
    }
  }
  await loginAndRedirect()
  throw new Error('Redirecting to login')
}

export async function bootstrapAuth(): Promise<'ready' | 'redirecting'> {
  const url = new URL(window.location.href)
  const code = url.searchParams.get('code')
  const state = url.searchParams.get('state')
  const error = url.searchParams.get('error')
  if (code) {
    const expectedState = sessionStorage.getItem(STATE_KEY)
    const verifier = sessionStorage.getItem(VERIFIER_KEY)
    if (!state || state !== expectedState || !verifier) {
      clearTokens()
      await loginAndRedirect()
      return 'redirecting'
    }
    const redirectUri = `${window.location.origin}/`
    const body = new URLSearchParams({
      grant_type: 'authorization_code',
      client_id: CLIENT_ID,
      code,
      redirect_uri: redirectUri,
      code_verifier: verifier,
    })
    try {
      const response = await fetch(TOKEN_ENDPOINT, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: body.toString(),
      })
      if (!response.ok) throw new Error('Token exchange failed')
      const tokens = (await response.json()) as TokenResponse
      saveTokens(tokens)
      sessionStorage.removeItem(VERIFIER_KEY)
      sessionStorage.removeItem(STATE_KEY)
      const target = sessionStorage.getItem(TARGET_KEY) || '/vocabularies'
      sessionStorage.removeItem(TARGET_KEY)
      const targetUrl = new URL(target, window.location.origin)
      for (const key of ['code', 'state', 'session_state', 'iss']) {
        targetUrl.searchParams.delete(key)
      }
      window.history.replaceState({}, '', targetUrl.pathname + targetUrl.search + targetUrl.hash)
      return 'ready'
    } catch {
      clearTokens()
      sessionStorage.removeItem(VERIFIER_KEY)
      sessionStorage.removeItem(STATE_KEY)
      await loginAndRedirect()
      return 'redirecting'
    }
  }
  if (error) {
    clearTokens()
    await loginAndRedirect()
    return 'redirecting'
  }
  hydrateAuth()
  const token = sessionStorage.getItem(ACCESS_TOKEN_KEY)
  const expiresAt = Number(sessionStorage.getItem(EXPIRES_AT_KEY) ?? '0')
  if (token && Date.now() < expiresAt - 5000) return 'ready'
  if (token || sessionStorage.getItem(REFRESH_TOKEN_KEY)) {
    if (await refreshAccessToken()) return 'ready'
  }
  clearTokens()
  await loginAndRedirect()
  return 'redirecting'
}
