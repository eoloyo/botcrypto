<script setup lang="ts">
import Button from 'primevue/button';
import AppHeader from '@/components/AppHeader.vue';
import { authState, login } from '@/auth';
</script>

<template>
  <div class="min-h-screen bg-gray-50 text-gray-900">
    <p v-if="authState.status === 'loading'" class="p-8">Loading...</p>
    <div v-else-if="authState.status === 'error'" class="p-8">
      <div role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">
        {{ authState.error ?? 'The application could not be started.' }}
      </div>
    </div>
    <div v-else-if="authState.status === 'unauthenticated'" class="p-8">
      <p class="mb-4">You are not logged in.</p>
      <Button label="Log in" class="rounded bg-blue-700 px-4 py-2 text-white" @click="login" />
    </div>
    <div v-else>
      <AppHeader />
      <main class="mx-auto max-w-7xl p-4">
        <RouterView />
      </main>
    </div>
  </div>
</template>
