export interface AppConfig {
  apiBase: string;
  keycloakUrl: string;
  realm: string;
  clientId: string;
  uiOrigin: string;
}

export const appConfig: AppConfig = {
  apiBase: '/v1',
  keycloakUrl: 'http://localhost:8193',
  realm: 'simpl',
  clientId: 'vocabulary-manager-ui',
  uiOrigin: 'http://localhost:4433',
};

export async function loadConfig(): Promise<AppConfig> {
  try {
    const response = await fetch('/app-config.json', { cache: 'no-store' });
    if (response.ok) {
      const body = (await response.json()) as Partial<AppConfig>;
      Object.assign(appConfig, body);
    }
  } catch {
    // The defaults match the local build profile.
  }
  return appConfig;
}
