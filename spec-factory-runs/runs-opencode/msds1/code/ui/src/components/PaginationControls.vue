<script setup lang="ts">
defineProps<{ page: number; totalPages: number }>();
const emit = defineEmits<{ (e: 'previous'): void; (e: 'next'): void }>();
</script>

<template>
  <nav aria-label="Pagination" class="flex items-center gap-3 mt-4">
    <button type="button" class="btn" :disabled="page <= 1" @click="emit('previous')">
      Previous page
    </button>
    <span>Page {{ page }} of {{ totalPages }}</span>
    <button type="button" class="btn" :disabled="page >= totalPages" @click="emit('next')">
      Next page
    </button>
  </nav>
</template>
