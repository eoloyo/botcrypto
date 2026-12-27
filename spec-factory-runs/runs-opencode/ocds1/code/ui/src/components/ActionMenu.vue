<template>
  <div ref="root" class="relative inline-block text-left" @keydown.esc.stop="close">
    <button
      type="button"
      class="btn"
      :aria-label="label"
      aria-haspopup="menu"
      :aria-expanded="open ? 'true' : 'false'"
      @click.stop="toggle"
    >
      Actions
    </button>
    <div
      v-if="open"
      role="menu"
      :aria-label="label"
      class="absolute right-0 z-20 mt-1 w-56 rounded-md border border-slate-200 bg-white py-1 shadow-lg"
      @click.stop
    >
      <button
        v-for="item in items"
        :key="item.label"
        type="button"
        role="menuitem"
        class="block w-full px-3 py-2 text-left text-sm text-slate-800 hover:bg-slate-100"
        @click="select(item)"
      >
        {{ item.label }}
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'

export interface ActionMenuItem {
  label: string
  onSelect: () => void
}

defineProps<{
  label: string
  items: ActionMenuItem[]
}>()

const open = ref(false)
const root = ref<HTMLElement | null>(null)

function toggle(): void {
  open.value = !open.value
}

function close(): void {
  open.value = false
}

function select(item: ActionMenuItem): void {
  open.value = false
  item.onSelect()
}

function onDocumentClick(event: MouseEvent): void {
  if (root.value && !root.value.contains(event.target as Node)) {
    open.value = false
  }
}

onMounted(() => document.addEventListener('click', onDocumentClick))
onBeforeUnmount(() => document.removeEventListener('click', onDocumentClick))
</script>
