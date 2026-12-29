import { createApp } from 'vue'
import PrimeVue from 'primevue/config'
import App from './App.vue'
import { router } from './router'
import './style.css'

const app = createApp(App)
// PrimeVue in unstyled mode, styled with Tailwind (D185).
app.use(PrimeVue, { unstyled: true })
app.use(router)
app.mount('#app')
