// OIDC authorization code flow with PKCE against the Keycloak realm of E1 (D18, D40).
// A user without a token is sent to the Keycloak login page.

const KC = (import.meta as any).env?.VITE_KEYCLOAK_URL || 'http://localhost:8193'
const REALM = 'simpl'
const CLIENT = 'vocabulary-manager-ui'

interface TokenSet { accessToken: string; expiresAt: number }

function base64url(bytes: Uint8Array): string {
  let s = ''
  bytes.forEach(b => (s += String.fromCharCode(b)))
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

async function sha256(text: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
  return base64url(new Uint8Array(digest))
}

function randomString(length: number): string {
  const bytes = new Uint8Array(length)
  crypto.getRandomValues(bytes)
  return base64url(bytes).slice(0, length)
}

export function getToken(): string | null {
  const raw = sessionStorage.getItem('vm.token')
  if (!raw) return null
  try {
    const set = JSON.parse(raw) as TokenSet
    if (Date.now() / 1000 > set.expiresAt - 10) return null
    return set.accessToken
  } catch {
    return null
  }
}

export function isAdmin(): boolean {
  return roles().includes('GA_VOCABULARY_ADMIN')
}

export function hasRole(): boolean {
  const r = roles()
  return r.includes('GA_VOCABULARY_ADMIN') || r.includes('GA_VOCABULARY_VIEWER')
}

export function roles(): string[] {
  const token = getToken()
  if (!token) return []
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')))
    return payload?.realm_access?.roles || []
  } catch {
    return []
  }
}

export function userName(): string {
  const token = getToken()
  if (!token) return ''
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')))
    return payload?.email || payload?.preferred_username || ''
  } catch {
    return ''
  }
}

export async function login(): Promise<void> {
  const state = randomString(32)
  const verifier = randomString(64)
  const challenge = await sha256(verifier)
  sessionStorage.setItem('vm.oidc', JSON.stringify({ state, verifier }))
  const redirectUri = window.location.origin + '/auth/callback'
  const params = new URLSearchParams({
    client_id: CLIENT,
    redirect_uri: redirectUri,
    response_type: 'code',
    scope: 'openid',
    state,
    code_challenge: challenge,
    code_challenge_method: 'S256'
  })
  window.location.assign(`${KC}/realms/${REALM}/protocol/openid-connect/auth?${params}`)
}

export async function handleCallback(code: string, state: string): Promise<boolean> {
  const raw = sessionStorage.getItem('vm.oidc')
  if (!raw) return false
  const saved = JSON.parse(raw)
  if (saved.state !== state) return false
  const body = new URLSearchParams({
    grant_type: 'authorization_code',
    client_id: CLIENT,
    code,
    redirect_uri: window.location.origin + '/auth/callback',
    code_verifier: saved.verifier
  })
  const response = await fetch(`${KC}/realms/${REALM}/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: body.toString()
  })
  if (!response.ok) return false
  const data = await response.json()
  const set: TokenSet = { accessToken: data.access_token, expiresAt: Date.now() / 1000 + (data.expires_in || 300) }
  sessionStorage.setItem('vm.token', JSON.stringify(set))
  sessionStorage.removeItem('vm.oidc')
  return true
}

export function logout(): void {
  sessionStorage.removeItem('vm.token')
  login()
}
