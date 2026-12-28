import { createApp } from 'vue';
import PrimeVue from 'primevue/config';
import App from './App.vue';
import router from './router';
import { loadConfig } from './config';
import { loadUser, login } from './auth';
import './style.css';

await loadConfig();

router.beforeEach(async (to) => {
  if (to.name === 'callback') {
    return true;
  }
  const user = await loadUser();
  if (!user) {
    await login(to.fullPath);
    return false;
  }
  return true;
});

const app = createApp(App);
app.use(router);
app.use(PrimeVue, { unstyled: true });
app.mount('#app');
