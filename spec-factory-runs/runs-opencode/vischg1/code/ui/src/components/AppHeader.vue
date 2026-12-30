<script setup lang="ts">
import Button from 'primevue/button';
import { authState, logout } from '@/auth';
</script>

<template>
  <header class="border-b border-gray-200 bg-white">
    <div class="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-4 p-4">
      <div class="flex flex-wrap items-center gap-6">
        <RouterLink to="/vocabularies" class="text-lg font-semibold">Vocabulary Manager</RouterLink>
        <nav class="flex gap-4" aria-label="Main">
          <RouterLink to="/vocabularies" class="text-blue-700 hover:underline">
            Vocabularies
          </RouterLink>
          <RouterLink to="/external-vocabularies" class="text-blue-700 hover:underline">
            External vocabularies
          </RouterLink>
        </nav>
      </div>
      <div class="flex items-center gap-4">
        <span v-if="authState.userName" class="text-sm text-gray-600">{{
          authState.userName
        }}</span>
        <Button
          label="Log out"
          class="rounded border border-gray-400 px-3 py-1 text-sm hover:bg-gray-100"
          @click="logout"
        />
      </div>
    </div>
  </header>
</template>
