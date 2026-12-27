import { createApp } from 'vue'
import PrimeVue from 'primevue/config'
import App from './App.vue'
import { bootstrapAuth } from './auth'
import { hydrateExternalFlash } from './flash'
import { refreshFlashFromStorage } from './flash'
import './style.css'

async function start(): Promise<void> {
  try {
    const result = await bootstrapAuth()
    if (result === 'redirecting') return
  } catch {
    return
  }
  refreshFlashFromStorage()
  hydrateExternalFlash()
  const { router } = await import('./router')
  createApp(App).use(router).use(PrimeVue, { unstyled: true }).mount('#app')
}

void start()
