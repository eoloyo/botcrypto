<script setup lang="ts">
// Shown when a user without the required role opens a restricted URL (D18).
import { TEXT } from '../texts'
</script>

<template>
  <p role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">{{ TEXT.notAuthorized }}</p>
</template>
