<script setup lang="ts">
// A labelled form field (labels as decided in D60). Required fields show a visible
// '*' after the label while the label text itself stays as decided (D141). The
// message line always keeps its space, so an error that appears never moves the
// Submit button away from the pointer (D101).
withDefaults(
  defineProps<{
    id: string;
    label: string;
    required?: boolean;
    message?: string;
    messageKind?: 'error' | 'ok' | 'info';
  }>(),
  { required: false, message: '', messageKind: 'error' },
);
</script>

<template>
  <div class="mb-4">
    <label :for="id" class="mb-1 block text-sm font-medium">
      {{ label }}<span v-if="required" aria-hidden="true" class="text-red-700"> *</span>
    </label>
    <slot />
    <p
      class="mt-1 min-h-5 text-sm"
      :class="
        messageKind === 'ok'
          ? 'text-green-700'
          : messageKind === 'info'
            ? 'text-gray-600'
            : 'text-red-700'
      "
      :role="message && messageKind === 'error' ? 'alert' : undefined"
    >
      {{ message }}
    </p>
  </div>
</template>
