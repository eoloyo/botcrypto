<script setup lang="ts">
// One alert element per event, holding the decided text followed by the problem
// detail (D114). Error messages have role alert (D75).
defineProps<{ message: string }>();
</script>

<template>
  <div role="alert" class="mb-4 rounded border border-red-300 bg-red-50 p-3 text-red-800">
    {{ message }}
  </div>
</template>
