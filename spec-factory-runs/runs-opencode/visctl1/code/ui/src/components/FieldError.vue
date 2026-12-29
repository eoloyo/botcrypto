<script setup lang="ts">
// Field error text with reserved space, so an error that appears on blur
// never moves the Submit button away from the pointer (D101).
defineProps<{ id?: string; message: string | null }>()
</script>

<template>
  <p :id="id" class="min-h-5 text-sm text-red-700" :role="message ? 'alert' : undefined">{{ message || '' }}</p>
</template>
