<script setup lang="ts">
import type { FlashWarning } from '../flash';
import { warningCountText } from '../problems';

defineProps<{ warnings: FlashWarning[] }>();
</script>

<template>
  <section v-if="warnings.length > 0" aria-label="Validation warnings" class="status-box mb-4">
    <p role="status" class="font-semibold mb-1">{{ warningCountText(warnings.length) }}</p>
    <ul class="list-disc pl-5 space-y-1 text-sm">
      <li v-for="(warning, index) in warnings" :key="index">
        <span>{{ warning.description }}</span>
        <span v-if="warning.location"> ({{ warning.location }})</span>
      </li>
    </ul>
  </section>
</template>
