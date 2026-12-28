<script setup lang="ts">
import { computed } from 'vue';

const props = defineProps<{ label: string; sortKey: string; currentSort: string }>();
const emit = defineEmits<{ (e: 'sort', value: string): void }>();

const direction = computed(() => {
  if (props.currentSort === props.sortKey) {
    return 'ascending';
  }
  if (props.currentSort === `-${props.sortKey}`) {
    return 'descending';
  }
  return 'none';
});

const arrow = computed(() =>
  direction.value === 'ascending' ? '▲' : direction.value === 'descending' ? '▼' : '',
);
</script>

<template>
  <th :aria-sort="direction">
    <button
      type="button"
      class="font-semibold text-left"
      @click="emit('sort', direction === 'ascending' ? `-${sortKey}` : sortKey)"
    >
      {{ label }} <span aria-hidden="true">{{ arrow }}</span>
    </button>
  </th>
</template>
