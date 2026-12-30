<script setup lang="ts">
import { computed } from 'vue';

// A sortable column header (D23, D50, D163): the th carries aria-sort, the header
// holds a button and an arrow shows the direction of the active sort.
const props = defineProps<{
  label: string;
  sortKey: string;
  activeKey: string;
  direction: 'asc' | 'desc';
}>();

const emit = defineEmits<{ sort: [key: string] }>();

const active = computed(() => props.activeKey === props.sortKey);
const ariaSort = computed(() => {
  if (!active.value) return 'none';
  return props.direction === 'asc' ? 'ascending' : 'descending';
});
</script>

<template>
  <th scope="col" :aria-sort="ariaSort" class="px-3 py-2 text-left text-sm font-semibold">
    <button
      type="button"
      class="inline-flex items-center gap-1 hover:underline"
      @click="emit('sort', sortKey)"
    >
      {{ label }}
      <svg
        v-if="active"
        xmlns="http://www.w3.org/2000/svg"
        viewBox="0 0 10 10"
        class="h-3 w-3"
        aria-hidden="true"
      >
        <path v-if="direction === 'asc'" d="M5 2 L9 8 H1 Z" fill="currentColor" />
        <path v-else d="M5 8 L1 2 H9 Z" fill="currentColor" />
      </svg>
    </button>
  </th>
</template>
