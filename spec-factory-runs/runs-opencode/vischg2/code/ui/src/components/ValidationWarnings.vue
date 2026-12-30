<script setup lang="ts">
import { computed } from 'vue';
import type { ValidationWarning } from '@/api/types';

// The validation warnings of a successful creation (D10, D14): a region named
// 'Validation warnings' whose first line announces the number of warnings (D90, D109).
const props = defineProps<{ warnings: ValidationWarning[] }>();

const countText = computed(() =>
  props.warnings.length === 1 ? '1 warning found' : `${props.warnings.length} warnings found`,
);
</script>

<template>
  <section
    aria-label="Validation warnings"
    class="mb-4 rounded border border-yellow-300 bg-yellow-50 p-4"
  >
    <p role="status" class="font-medium text-yellow-800">{{ countText }}</p>
    <ul class="mt-2 list-disc pl-5 text-sm text-yellow-800">
      <li v-for="(warning, index) in warnings" :key="index" class="mb-1">
        <span>{{ warning.description }}</span>
        <span v-if="warning.location" class="block text-xs">{{ warning.location }}</span>
      </li>
    </ul>
  </section>
</template>
