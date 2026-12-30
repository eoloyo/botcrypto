import { computed, reactive } from 'vue';
import Keycloak from 'keycloak-js';
import type { UiConfig } from '@/config';

// Keycloak realm 'simpl', public client 'vocabulary-manager-ui' with PKCE (E1, D40).
// Realm roles: GA_VOCABULARY_ADMIN (read and write) and GA_VOCABULARY_VIEWER (read),
// read from realm_access.roles of the token (D16).

export const ROLE_ADMIN = 'GA_VOCABULARY_ADMIN';
export const ROLE_VIEWER = 'GA_VOCABULARY_VIEWER';

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated' | 'error';

export interface AuthState {
  status: AuthStatus;
  userName: string | null;
  roles: string[];
  error: string | null;
}

export const authState = reactive<AuthState>({
  status: 'loading',
  userName: null,
  roles: [],
  error: null,
});

export const isAdmin = computed(() => authState.roles.includes(ROLE_ADMIN));
export const isViewer = computed(() => authState.roles.includes(ROLE_VIEWER));
export const canRead = computed(() => isAdmin.value || isViewer.value);

let keycloak: Keycloak | null = null;

export async function initAuth(config: UiConfig): Promise<void> {
  keycloak = new Keycloak({
    url: config.keycloakUrl,
    realm: config.realm,
    clientId: config.clientId,
  });
  try {
    // login-required sends a user without a token to the Keycloak login page (D18).
    // checkLoginIframe is off: the CSP of D123 allows no third-party frames.
    const authenticated = await keycloak.init({
      onLoad: 'login-required',
      checkLoginIframe: false,
      pkceMethod: 'S256',
    });
    if (authenticated) {
      readToken();
      authState.status = 'authenticated';
    } else {
      authState.status = 'unauthenticated';
    }
  } catch {
    authState.status = 'error';
    authState.error = 'The login service could not be reached. Retry later or contact support.';
  }
}

interface TokenParsed {
  preferred_username?: string;
  email?: string;
  realm_access?: { roles?: string[] };
}

function readToken(): void {
  const parsed = (keycloak?.tokenParsed ?? {}) as TokenParsed;
  authState.roles = parsed.realm_access?.roles ?? [];
  authState.userName = parsed.preferred_username ?? parsed.email ?? null;
}

export function login(): void {
  keycloak?.login();
}

export function logout(): void {
  keycloak?.logout({ redirectUri: window.location.origin + '/' });
}

/** A valid access token for the API client; refreshes it when it expires soon. */
export async function getToken(): Promise<string | null> {
  if (!keycloak) return null;
  try {
    await keycloak.updateToken(30);
    return keycloak.token ?? null;
  } catch {
    // The session is no longer valid: send the user to the login page (D18).
    login();
    return null;
  }
}
