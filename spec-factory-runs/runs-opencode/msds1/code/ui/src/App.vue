<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router';
import { authState, logout } from './auth';
</script>

<template>
  <div class="min-h-screen flex flex-col">
    <header class="bg-white border-b border-slate-200">
      <div class="mx-auto max-w-7xl px-4 py-3 flex flex-wrap items-center gap-6">
        <span class="font-bold text-lg">Vocabulary Manager</span>
        <nav aria-label="Main" class="flex items-center gap-4">
          <RouterLink to="/vocabularies" class="underline-offset-4 hover:underline"
            >Vocabularies</RouterLink
          >
          <RouterLink to="/external-vocabularies" class="underline-offset-4 hover:underline"
            >External vocabularies</RouterLink
          >
        </nav>
        <div class="ml-auto flex items-center gap-3 text-sm">
          <span v-if="authState.user">Signed in</span>
          <button v-if="authState.user" type="button" class="btn" @click="logout">Sign out</button>
        </div>
      </div>
    </header>
    <main class="mx-auto w-full max-w-7xl px-4 py-6 flex-1">
      <RouterView />
    </main>
  </div>
</template>
