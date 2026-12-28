<script setup lang="ts">
import type { ProblemIssue } from '../problems';
import { errorCountText } from '../problems';

defineProps<{ issues: ProblemIssue[]; truncated?: boolean }>();
</script>

<template>
  <section aria-label="Validation report" class="card mb-4">
    <p role="alert" class="font-semibold text-red-800 mb-2">{{ errorCountText(issues.length) }}</p>
    <ul class="list-disc pl-5 space-y-1 text-sm">
      <li v-for="(issue, index) in issues" :key="index">
        <span>{{ issue.detail }}</span>
        <span v-if="issue.location"> ({{ issue.location }})</span>
      </li>
    </ul>
    <p v-if="truncated" class="text-sm mt-2">The report was truncated to the first 1000 errors.</p>
  </section>
</template>
