<script setup lang="ts">
import type { Issue, ValidationWarning } from "../types";

withDefaults(
  defineProps<{
    issues?: Issue[];
    warnings?: ValidationWarning[];
  }>(),
  { issues: () => [], warnings: () => [] },
);
</script>

<template>
  <section v-if="issues.length" aria-label="Validation report" class="report">
    <p role="alert">
      {{ issues.length }} {{ issues.length === 1 ? "error" : "errors" }} found
    </p>
    <ul>
      <li v-for="(issue, index) in issues" :key="index">
        <span>{{ issue.detail }}</span>
        <span v-if="issue.location"> {{ issue.location }}</span>
      </li>
    </ul>
  </section>
  <section
    v-if="warnings.length"
    aria-label="Validation warnings"
    class="report"
  >
    <p role="status">
      {{ warnings.length }}
      {{ warnings.length === 1 ? "warning" : "warnings" }} found
    </p>
    <ul>
      <li v-for="(warning, index) in warnings" :key="index">
        <span>{{ warning.description }}</span>
        <span> {{ warning.location }}</span>
      </li>
    </ul>
  </section>
</template>
