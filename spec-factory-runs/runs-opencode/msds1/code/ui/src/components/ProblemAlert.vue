<script setup lang="ts">
import type { ProblemView } from '../problems';

defineProps<{ view: ProblemView | null }>();
</script>

<template>
  <div v-if="view && (view.text || view.detail)" role="alert" class="alert mb-4">
    <span>{{ view.text }}</span>
    <span v-if="view.detail && view.detail !== view.text"> {{ view.detail }}</span>
  </div>
</template>
