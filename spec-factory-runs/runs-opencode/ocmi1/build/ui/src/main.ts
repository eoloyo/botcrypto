import { createApp } from "vue";
import PrimeVue from "primevue/config";
import App from "./App.vue";
import { authentication } from "./auth";
import { router } from "./router";
import "./style.css";

await authentication;

createApp(App).use(router).use(PrimeVue, { unstyled: true }).mount("#app");
