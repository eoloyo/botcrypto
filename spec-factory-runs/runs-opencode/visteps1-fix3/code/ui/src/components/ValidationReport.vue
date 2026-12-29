<script setup lang="ts">
import { computed } from 'vue';
import type { ProblemIssue } from '@/api/client';

// The validation report of a failed creation (D14): a region named 'Validation
// report' whose first line announces the number of errors (D90, D109).
const props = defineProps<{ issues: ProblemIssue[] }>();

const countText = computed(() =>
  props.issues.length === 1 ? '1 error found' : `${props.issues.length} errors found`,
);
</script>

<template>
  <section aria-label="Validation report" class="mb-4 rounded border border-red-300 bg-red-50 p-4">
    <p role="alert" class="font-medium text-red-800">{{ countText }}</p>
    <ul class="mt-2 list-disc pl-5 text-sm text-red-800">
      <li v-for="(issue, index) in issues" :key="index" class="mb-1">
        <span>{{ issue.detail }}</span>
        <span v-if="issue.location" class="block text-xs">{{ issue.location }}</span>
      </li>
    </ul>
  </section>
</template>
