<script setup lang="ts">
// Success messages have role status (D75).
defineProps<{ message: string }>();
</script>

<template>
  <div role="status" class="mb-4 rounded border border-green-300 bg-green-50 p-3 text-green-800">
    {{ message }}
  </div>
</template>
