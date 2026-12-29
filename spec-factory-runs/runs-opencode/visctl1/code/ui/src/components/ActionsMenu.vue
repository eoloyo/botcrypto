<script setup lang="ts">
// One actions menu button per row, named 'Actions for <Name>' (D75).
import { ref, onMounted, onBeforeUnmount } from 'vue'
import type { MenuItem } from '../menu'

defineProps<{ label: string; items: MenuItem[] }>()
const emit = defineEmits<{ select: [action: string] }>()

const open = ref(false)
const root = ref<HTMLDivElement | null>(null)

function toggle() {
  open.value = !open.value
}

function choose(action: string) {
  open.value = false
  emit('select', action)
}

function onDocumentClick(event: MouseEvent) {
  if (root.value && !root.value.contains(event.target as Node)) open.value = false
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') open.value = false
}

onMounted(() => {
  document.addEventListener('click', onDocumentClick)
  document.addEventListener('keydown', onKeydown)
})
onBeforeUnmount(() => {
  document.removeEventListener('click', onDocumentClick)
  document.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <div ref="root" class="relative inline-block text-left">
    <button
      type="button"
      class="px-2 py-1 border border-gray-400 rounded text-sm hover:bg-gray-100"
      :aria-label="label"
      aria-haspopup="menu"
      :aria-expanded="open"
      @click.stop="toggle"
    >
      Actions
    </button>
    <div
      v-if="open"
      role="menu"
      :aria-label="label"
      class="absolute right-0 z-20 mt-1 w-56 rounded border border-gray-300 bg-white shadow-lg py-1"
    >
      <button
        v-for="item in items"
        :key="item.action"
        type="button"
        role="menuitem"
        class="block w-full text-left px-4 py-2 text-sm hover:bg-gray-100"
        @click="choose(item.action)"
      >
        {{ item.label }}
      </button>
    </div>
  </div>
</template>
