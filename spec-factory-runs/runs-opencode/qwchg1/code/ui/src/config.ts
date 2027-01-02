export interface UiConfig {
  keycloakUrl: string;
  realm: string;
  clientId: string;
}

// Local defaults of the build profile (E4). stack.sh writes ui/dist/config.json with
// the values of the run; the file is fetched at runtime before keycloak-js starts.
const DEFAULT_CONFIG: UiConfig = {
  keycloakUrl: 'http://localhost:8193',
  realm: 'simpl',
  clientId: 'vocabulary-manager-ui',
};

export async function loadConfig(): Promise<UiConfig> {
  try {
    const response = await fetch('/config.json', { headers: { Accept: 'application/json' } });
    if (!response.ok) throw new Error(`config.json answered with status ${response.status}`);
    const body = (await response.json()) as Partial<UiConfig>;
    return {
      keycloakUrl: body.keycloakUrl ?? DEFAULT_CONFIG.keycloakUrl,
      realm: body.realm ?? DEFAULT_CONFIG.realm,
      clientId: body.clientId ?? DEFAULT_CONFIG.clientId,
    };
  } catch (error) {
    // The dev server has no dist/config.json; the production bundle always carries it.
    if (import.meta.env.DEV) return DEFAULT_CONFIG;
    throw error;
  }
}
