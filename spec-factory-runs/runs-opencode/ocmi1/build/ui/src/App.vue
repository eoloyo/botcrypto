<script setup lang="ts">
import { notification, clearNotification } from "./notification";
import { logout } from "./auth";
</script>

<template>
  <a class="skip-link" href="#main-content">Skip to main content</a>
  <header>
    <nav aria-label="Main navigation">
      <RouterLink to="/vocabularies">Vocabularies</RouterLink>
      <RouterLink to="/external-vocabularies">External vocabularies</RouterLink>
      <button type="button" @click="logout">Log out</button>
    </nav>
  </header>
  <div v-if="notification.message" role="status" class="notification">
    <span>{{ notification.message }}</span>
    <button
      type="button"
      aria-label="Dismiss notification"
      @click="clearNotification"
    >
      ×
    </button>
  </div>
  <main id="main-content">
    <RouterView />
  </main>
</template>
