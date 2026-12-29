<script setup lang="ts">
// The warnings panel: a region named 'Validation warnings' whose first line,
// with role status, says how many warnings were found (D14, D75, D90, D109).
import type { Warning } from '../types'
import { countWarnings } from '../texts'

defineProps<{ warnings: Warning[] }>()
</script>

<template>
  <section aria-label="Validation warnings" class="mb-4 rounded border border-amber-300 bg-amber-50 p-4">
    <p role="status" class="font-semibold text-amber-800">{{ countWarnings(warnings.length) }}</p>
    <ul class="mt-2 list-disc pl-5 text-sm text-amber-900">
      <li v-for="(warning, index) in warnings" :key="index" class="mb-1">
        <span>{{ warning.description }}</span>
        <span v-if="warning.location" class="block text-xs text-amber-700">Location: {{ warning.location }}</span>
      </li>
    </ul>
  </section>
</template>
