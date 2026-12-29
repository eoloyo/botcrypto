<script setup lang="ts">
// The OIDC redirect endpoint: exchanges the code for a token (D18, D40).
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { handleCallback } from '../auth'

const route = useRoute()
const router = useRouter()
const error = ref<string | null>(null)

onMounted(async () => {
  const code = String(route.query.code || '')
  const state = String(route.query.state || '')
  if (!code) {
    error.value = 'The login response did not contain a code.'
    return
  }
  const ok = await handleCallback(code, state)
  if (ok) {
    router.replace('/vocabularies')
  } else {
    error.value = 'The login could not be completed.'
  }
})
</script>

<template>
  <div>
    <p v-if="error" role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">{{ error }}</p>
    <p v-else class="py-8 text-center text-gray-600">Logging in...</p>
  </div>
</template>
