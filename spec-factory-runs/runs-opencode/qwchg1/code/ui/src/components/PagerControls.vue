<script setup lang="ts">
// Page controls of the list (D34, D115): 'Previous page', 'Next page' and the text
// 'Page <n> of <m>'. With no results there is no page counter (D177).
defineProps<{ page: number; totalPages: number; total: number }>();

const emit = defineEmits<{ previous: []; next: [] }>();
</script>

<template>
  <div v-if="total > 0" class="mt-4 flex items-center gap-4">
    <button
      type="button"
      class="rounded border border-gray-400 px-3 py-1 text-sm hover:bg-gray-100 disabled:opacity-50"
      :disabled="page <= 1"
      @click="emit('previous')"
    >
      Previous page
    </button>
    <span class="text-sm">Page {{ page }} of {{ totalPages }}</span>
    <button
      type="button"
      class="rounded border border-gray-400 px-3 py-1 text-sm hover:bg-gray-100 disabled:opacity-50"
      :disabled="page >= totalPages"
      @click="emit('next')"
    >
      Next page
    </button>
  </div>
</template>
