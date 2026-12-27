<template>
  <div class="min-h-screen">
    <header class="border-b border-slate-200 bg-white">
      <div class="mx-auto flex max-w-6xl flex-wrap items-center gap-6 px-4 py-3">
        <RouterLink to="/vocabularies" class="text-lg font-semibold text-slate-900">
          Vocabulary Manager
        </RouterLink>
        <nav aria-label="Main" class="flex gap-4">
          <RouterLink to="/vocabularies" class="nav-link">Vocabularies</RouterLink>
          <RouterLink to="/external-vocabularies" class="nav-link">
            External vocabularies
          </RouterLink>
        </nav>
      </div>
    </header>
    <main class="mx-auto max-w-6xl px-4 py-6">
      <RouterView />
    </main>
  </div>
</template>

<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'
</script>
