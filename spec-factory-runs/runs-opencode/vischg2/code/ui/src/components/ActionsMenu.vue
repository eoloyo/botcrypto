<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

// One actions menu button per row, named 'Actions for <Name>' (version rows
// 'Actions for version <n>', D75). Built locally instead of a PrimeVue overlay
// because the CSP of D123 (style-src 'self') blocks the inline positioning styles
// overlay components rely on; see UI-NOTES.md.
//
// Keyboard (Q6, NFR-10): the button opens with Enter, Space, ArrowDown or ArrowUp;
// the arrow keys move through the items with wrap-around, Home and End jump to the
// first and last item, Escape closes the menu and returns the focus to the button,
// and Tab moves through the items and out of the menu like any other control.
defineProps<{
  label: string;
  items: { label: string; action: () => void }[];
}>();

const open = ref(false);
const root = ref<HTMLDivElement | null>(null);
const menuButton = ref<HTMLButtonElement | null>(null);
const menu = ref<HTMLDivElement | null>(null);

function toggle(): void {
  open.value = !open.value;
}

function select(item: { label: string; action: () => void }): void {
  open.value = false;
  item.action();
  // Keep the keyboard user on the row: if the action did not move the focus
  // itself (a dialog of D209 focuses its own Cancel button after this), the
  // focus returns to the menu button instead of being lost with the menu.
  menuButton.value?.focus();
}

function menuItems(): HTMLButtonElement[] {
  if (!menu.value) return [];
  return Array.from(menu.value.querySelectorAll<HTMLButtonElement>('button')).filter(
    (element) => !element.disabled,
  );
}

async function focusItem(index: number): Promise<void> {
  await nextTick();
  const items = menuItems();
  if (items.length === 0) return;
  const wrapped = ((index % items.length) + items.length) % items.length;
  items[wrapped].focus();
}

function onButtonKeydown(event: KeyboardEvent): void {
  if (event.key === 'ArrowDown') {
    event.preventDefault();
    if (!open.value) open.value = true;
    void focusItem(0);
  } else if (event.key === 'ArrowUp') {
    event.preventDefault();
    if (!open.value) open.value = true;
    void focusItem(-1);
  } else if (event.key === 'Home' && open.value) {
    // Enter and Space keep the focus on the button, so Home and End also work from there.
    event.preventDefault();
    void focusItem(0);
  } else if (event.key === 'End' && open.value) {
    event.preventDefault();
    void focusItem(-1);
  }
}

function onMenuKeydown(event: KeyboardEvent): void {
  const items = menuItems();
  const index = items.indexOf(document.activeElement as HTMLButtonElement);
  switch (event.key) {
    case 'ArrowDown':
      event.preventDefault();
      void focusItem(index + 1);
      break;
    case 'ArrowUp':
      event.preventDefault();
      void focusItem(index - 1);
      break;
    case 'Home':
      event.preventDefault();
      void focusItem(0);
      break;
    case 'End':
      event.preventDefault();
      void focusItem(-1);
      break;
    case 'Escape':
      event.preventDefault();
      open.value = false;
      menuButton.value?.focus();
      break;
  }
}

function onDocumentClick(event: MouseEvent): void {
  if (root.value && !root.value.contains(event.target as Node)) open.value = false;
}

function onDocumentKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') open.value = false;
}

onMounted(() => {
  document.addEventListener('click', onDocumentClick);
  document.addEventListener('keydown', onDocumentKeydown);
});

onBeforeUnmount(() => {
  document.removeEventListener('click', onDocumentClick);
  document.removeEventListener('keydown', onDocumentKeydown);
});
</script>

<template>
  <div ref="root" class="relative inline-block text-left">
    <button
      ref="menuButton"
      type="button"
      class="rounded border border-gray-400 px-2 py-1 text-sm hover:bg-gray-100"
      :aria-label="`Actions for ${label}`"
      aria-haspopup="menu"
      :aria-expanded="open"
      @click.stop="toggle"
      @keydown="onButtonKeydown"
    >
      Actions
    </button>
    <div
      v-if="open"
      ref="menu"
      role="menu"
      class="absolute right-0 z-20 mt-1 w-56 rounded border border-gray-200 bg-white py-1 shadow-lg"
      @keydown="onMenuKeydown"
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
