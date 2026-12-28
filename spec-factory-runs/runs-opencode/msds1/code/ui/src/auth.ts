import { reactive } from 'vue';
import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts';
import { appConfig } from './config';

export interface AppUser {
  accessToken: string;
  roles: string[];
  subject: string;
  displayName: string;
}

export const authState = reactive<{ user: AppUser | null }>({ user: null });

let manager: UserManager | null = null;

export function getManager(): UserManager {
  if (!manager) {
    manager = new UserManager({
      authority: `${appConfig.keycloakUrl}/realms/${appConfig.realm}`,
      client_id: appConfig.clientId,
      redirect_uri: `${window.location.origin}/auth/callback`,
      post_logout_redirect_uri: `${window.location.origin}/`,
      response_type: 'code',
      scope: 'openid',
      automaticSilentRenew: false,
      monitorSession: false,
      loadUserInfo: false,
      userStore: new WebStorageStateStore({ store: window.sessionStorage }),
      stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
    });
  }
  return manager;
}

export function resetManagerForTests(): void {
  manager = null;
}

export function decodeJwtPayload(token: string): Record<string, unknown> {
  try {
    const parts = token.split('.');
    if (parts.length < 2) {
      return {};
    }
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    const json = globalThis.atob(padded);
    return JSON.parse(json) as Record<string, unknown>;
  } catch {
    return {};
  }
}

export function rolesFromAccessToken(token: string): string[] {
  const payload = decodeJwtPayload(token);
  const realmAccess = payload.realm_access as { roles?: unknown } | undefined;
  if (!realmAccess || !Array.isArray(realmAccess.roles)) {
    return [];
  }
  return realmAccess.roles.filter((role): role is string => typeof role === 'string');
}

export function toAppUser(user: User): AppUser {
  const payload = decodeJwtPayload(user.access_token);
  const roles = rolesFromAccessToken(user.access_token);
  const subject = typeof payload.sub === 'string' ? payload.sub : '';
  const email =
    typeof payload.email === 'string'
      ? payload.email
      : typeof payload.preferred_username === 'string'
        ? payload.preferred_username
        : subject;
  return { accessToken: user.access_token, roles, subject, displayName: email };
}

export async function loadUser(): Promise<AppUser | null> {
  try {
    const user = await getManager().getUser();
    if (user && !user.expired) {
      authState.user = toAppUser(user);
      return authState.user;
    }
  } catch {
    // fall through to no user
  }
  authState.user = null;
  return null;
}

export async function login(returnTo?: string): Promise<void> {
  const state = returnTo ?? `${window.location.pathname}${window.location.search}`;
  await getManager().signinRedirect({ state });
}

export async function completeLogin(): Promise<string> {
  const user = await getManager().signinRedirectCallback();
  if (user) {
    authState.user = toAppUser(user);
  }
  const state = user?.state;
  return typeof state === 'string' && state.startsWith('/') ? state : '/vocabularies';
}

export async function logout(): Promise<void> {
  authState.user = null;
  await getManager().signoutRedirect();
}

export async function getAccessToken(): Promise<string | null> {
  if (authState.user) {
    return authState.user.accessToken;
  }
  const user = await loadUser();
  return user?.accessToken ?? null;
}

export function isAdmin(): boolean {
  return !!authState.user?.roles.includes('GA_VOCABULARY_ADMIN');
}

export function hasAnyRole(): boolean {
  return (
    !!authState.user?.roles.includes('GA_VOCABULARY_ADMIN') ||
    !!authState.user?.roles.includes('GA_VOCABULARY_VIEWER')
  );
}
