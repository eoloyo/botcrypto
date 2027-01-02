import { createApp } from 'vue';
import PrimeVue from 'primevue/config';
import BaseStyle from '@primevue/core/base/style';
import App from './App.vue';
import { configureApiClient } from '@/api/client';
import { authState, getToken, initAuth, login } from '@/auth';
import { loadConfig } from '@/config';
import { createAppRouter } from '@/router';
import './style.css';

// PrimeVue 4.5.5 injects its global base CSS into a <style> element on every
// component and directive mount, even in unstyled mode: BaseComponent._load and
// BaseDirective._loadCoreStyles call BaseStyle.loadCSS without an unstyled
// check, and the loaded-style registry is cleared on every mount, so marking
// styles as loaded cannot prevent it. The CSP of D123 (style-src 'self', no
// unsafe-inline, no nonce) forbids that inline style. In unstyled mode PrimeVue
// renders no classes of its own and the injected CSS never applied anyway, so
// the injection is disabled at its single choke point; all styling comes from
// the TailwindCSS bundle. See UI-NOTES.md.
interface StyleInjector {
  load: (style: unknown, options?: unknown) => object;
  loadCSS: (options?: unknown) => object;
  loadStyle: (options?: unknown, style?: unknown) => object;
}
const baseStyle = BaseStyle as unknown as StyleInjector;
baseStyle.load = () => ({});
baseStyle.loadCSS = () => ({});
baseStyle.loadStyle = () => ({});

async function start(): Promise<void> {
  const app = createApp(App);
  // PrimeVue in unstyled mode; all styling is TailwindCSS (D167). Unstyled mode is
  // also required by the CSP of D123, which allows no inline styles.
  app.use(PrimeVue, { unstyled: true });
  app.use(createAppRouter());
  configureApiClient({
    tokenProvider: getToken,
    onUnauthorized: () => login(),
  });
  try {
    const config = await loadConfig();
    await initAuth(config);
  } catch {
    authState.status = 'error';
    authState.error = 'The UI configuration could not be loaded. Retry later or contact support.';
  }
  app.mount('#app');
}

void start();
