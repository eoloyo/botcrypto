<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { completeLogin } from '../auth';

const router = useRouter();
const error = ref('');

onMounted(async () => {
  try {
    const target = await completeLogin();
    await router.replace(target);
  } catch {
    error.value = 'Sign in could not be completed. Try again.';
  }
});
</script>

<template>
  <div>
    <p v-if="!error">Signing in...</p>
    <div v-else role="alert" class="alert">{{ error }}</div>
  </div>
</template>
