<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { isAdmin, userName, logout } from './auth'

const route = useRoute()
const admin = computed(() => isAdmin())
const name = computed(() => userName())
const title = computed(() => (route.meta.title as string) || 'Vocabulary Manager')
</script>

<template>
  <div class="min-h-screen bg-gray-50 text-gray-900">
    <header class="bg-white border-b border-gray-200">
      <div class="max-w-6xl mx-auto px-4 py-3 flex items-center gap-6">
        <span class="font-semibold text-lg">Vocabulary Manager</span>
        <nav class="flex gap-4" aria-label="Main">
          <RouterLink
            to="/vocabularies"
            class="text-sm hover:underline"
            :class="route.path.startsWith('/vocabularies') ? 'font-semibold underline' : ''"
            :aria-current="route.path.startsWith('/vocabularies') ? 'page' : undefined"
            >Vocabularies</RouterLink
          >
          <RouterLink
            to="/external-vocabularies"
            class="text-sm hover:underline"
            :class="route.path.startsWith('/external-vocabularies') ? 'font-semibold underline' : ''"
            :aria-current="route.path.startsWith('/external-vocabularies') ? 'page' : undefined"
            >External vocabularies</RouterLink
          >
        </nav>
        <div class="ml-auto flex items-center gap-3 text-sm text-gray-600">
          <span v-if="name">{{ name }}</span>
          <button v-if="name" class="underline" @click="logout">Log out</button>
        </div>
      </div>
    </header>
    <main class="max-w-6xl mx-auto px-4 py-6">
      <h1 class="text-xl font-semibold mb-4">{{ title }}</h1>
      <RouterView />
    </main>
  </div>
</template>
