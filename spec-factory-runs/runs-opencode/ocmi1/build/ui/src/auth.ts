import Keycloak from "keycloak-js";

const keycloak = new Keycloak({
  url: import.meta.env.VITE_KEYCLOAK_URL || "http://localhost:8193",
  realm: "simpl",
  clientId: "vocabulary-manager-ui",
});

export const authentication = keycloak.init({
  onLoad: "login-required",
  pkceMethod: "S256",
});

export async function token(): Promise<string> {
  const refreshed = await keycloak.updateToken(30);
  if (!keycloak.token) {
    await keycloak.login();
    throw new Error("Authentication is required.");
  }
  return refreshed || !keycloak.isTokenExpired(30)
    ? keycloak.token
    : await keycloak.updateToken(30).then(() => keycloak.token || "");
}

export function roles(): string[] {
  const parsed = keycloak.tokenParsed as
    | { realm_access?: { roles?: string[] } }
    | undefined;
  return parsed?.realm_access?.roles || [];
}

export function isAdmin(): boolean {
  return roles().includes("GA_VOCABULARY_ADMIN");
}

export function hasVocabularyRole(): boolean {
  return isAdmin() || roles().includes("GA_VOCABULARY_VIEWER");
}

export function login(): void {
  void keycloak.login();
}

export function logout(): void {
  void keycloak.logout({
    redirectUri: window.location.origin + "/vocabularies",
  });
}
