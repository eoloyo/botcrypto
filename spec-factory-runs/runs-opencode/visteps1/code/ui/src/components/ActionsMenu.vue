<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue';

// One actions menu button per row, named 'Actions for <Name>' (version rows
// 'Actions for version <n>', D75). Built locally instead of a PrimeVue overlay
// because the CSP of D123 (style-src 'self') blocks the inline positioning styles
// overlay components rely on; see UI-NOTES.md.
defineProps<{
  label: string;
  items: { label: string; action: () => void }[];
}>();

const open = ref(false);
const root = ref<HTMLDivElement | null>(null);

function toggle(): void {
  open.value = !open.value;
}

function select(item: { label: string; action: () => void }): void {
  open.value = false;
  item.action();
}

function onDocumentClick(event: MouseEvent): void {
  if (root.value && !root.value.contains(event.target as Node)) open.value = false;
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') open.value = false;
}

onMounted(() => {
  document.addEventListener('click', onDocumentClick);
  document.addEventListener('keydown', onKeydown);
});

onBeforeUnmount(() => {
  document.removeEventListener('click', onDocumentClick);
  document.removeEventListener('keydown', onKeydown);
});
</script>

<template>
  <div ref="root" class="relative inline-block text-left">
    <button
      type="button"
      class="rounded border border-gray-400 px-2 py-1 text-sm hover:bg-gray-100"
      :aria-label="`Actions for ${label}`"
      aria-haspopup="menu"
      :aria-expanded="open"
      @click.stop="toggle"
    >
      Actions
    </button>
    <div
      v-if="open"
      role="menu"
      class="absolute right-0 z-20 mt-1 w-56 rounded border border-gray-200 bg-white py-1 shadow-lg"
    >
      <button
        v-for="item in items"
        :key="item.label"
        type="button"
        role="menuitem"
        class="block w-full px-4 py-2 text-left text-sm hover:bg-gray-100"
        @click="select(item)"
      >
        {{ item.label }}
      </button>
    </div>
  </div>
</template>
