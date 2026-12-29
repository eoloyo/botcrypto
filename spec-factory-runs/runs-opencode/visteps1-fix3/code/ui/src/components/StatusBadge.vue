<script setup lang="ts">
import { computed } from 'vue';
import { statusLabel } from '@/utils/format';

const props = defineProps<{ status: string }>();

const label = computed(() => statusLabel(props.status));
const colorClasses = computed(() => {
  if (props.status === 'ACTIVE') return 'bg-green-100 text-green-800';
  if (props.status === 'DEPRECATED') return 'bg-yellow-100 text-yellow-800';
  return 'bg-gray-100 text-gray-800';
});
</script>

<template>
  <span class="inline-block rounded px-2 py-0.5 text-sm font-medium" :class="colorClasses">
    {{ label }}
  </span>
</template>
