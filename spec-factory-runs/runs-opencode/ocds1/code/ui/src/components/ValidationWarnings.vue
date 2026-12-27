<template>
  <section
    v-if="warnings.length > 0"
    class="mt-4 rounded-md border border-amber-300 bg-amber-50 p-3"
    aria-label="Validation warnings"
  >
    <p role="status" class="font-semibold text-amber-900">{{ warningCountText }}</p>
    <ul class="mt-2 list-disc space-y-2 pl-5 text-sm text-amber-900">
      <li v-for="(warning, index) in warnings" :key="`${warning.code}-${index}`">
        <span>{{ warning.description }}</span>
        <span v-if="warning.location" class="block text-amber-800">
          Location: {{ warning.location }}
        </span>
      </li>
    </ul>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { VocabularyValidationWarning } from '../types'

const props = defineProps<{
  warnings: VocabularyValidationWarning[]
}>()

const warningCountText = computed(() =>
  props.warnings.length === 1 ? '1 warning found' : `${props.warnings.length} warnings found`,
)
</script>
