<template>
  <section
    class="mb-4 rounded-md border border-red-300 bg-red-50 p-3"
    aria-label="Validation report"
  >
    <p role="alert" class="font-semibold text-red-900">
      {{ errorCountText }}
    </p>
    <ul class="mt-2 list-disc space-y-2 pl-5 text-sm text-red-900">
      <li v-for="(issue, index) in issues" :key="index">
        <span>{{ issue.detail }}</span>
        <span v-if="issue.location" class="block text-red-800">Location: {{ issue.location }}</span>
      </li>
    </ul>
    <p v-if="truncated" class="mt-2 text-sm text-red-800">The validation report was truncated.</p>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ProblemIssue } from '../types'

const props = defineProps<{
  issues: ProblemIssue[]
  truncated?: boolean
}>()

const errorCountText = computed(() =>
  props.issues.length === 1 ? '1 error found' : `${props.issues.length} errors found`,
)
</script>
