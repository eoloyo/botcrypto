<script setup lang="ts">
// The validation report: a region named 'Validation report' whose first line,
// with role alert, says how many errors were found (D14, D75, D90, D109, D125).
import type { Issue } from '../api'
import { countErrors } from '../texts'

defineProps<{ issues: Issue[] }>()
</script>

<template>
  <section aria-label="Validation report" class="mb-4 rounded border border-red-300 bg-red-50 p-4">
    <p role="alert" class="font-semibold text-red-800">{{ countErrors(issues.length) }}</p>
    <ul class="mt-2 list-disc pl-5 text-sm text-red-900">
      <li v-for="(issue, index) in issues" :key="index" class="mb-1">
        <span>{{ issue.detail }}</span>
        <span v-if="issue.location" class="block text-xs text-red-700">Location: {{ issue.location }}</span>
      </li>
    </ul>
  </section>
</template>
