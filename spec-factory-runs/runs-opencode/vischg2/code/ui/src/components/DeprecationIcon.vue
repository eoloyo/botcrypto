<script setup lang="ts">
import { VOCABULARY_DEPRECATED_TEXT } from '@/utils/errorTexts';

// The warning icon of a DEPRECATED vocabulary row (D36, D72): its accessible name
// and tooltip carry the decided text; it is not visible row text.
</script>

<template>
  <span
    role="img"
    class="ml-1 inline-block align-middle text-yellow-600"
    :aria-label="VOCABULARY_DEPRECATED_TEXT"
    :title="VOCABULARY_DEPRECATED_TEXT"
  >
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 20 20"
      fill="currentColor"
      class="h-4 w-4"
      aria-hidden="true"
    >
      <path d="M10 2 L19 18 H1 Z" />
      <rect x="9.2" y="7" width="1.6" height="6" fill="white" />
      <circle cx="10" cy="15.4" r="1" fill="white" />
    </svg>
  </span>
</template>
