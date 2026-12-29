<script setup lang="ts">
// Confirmation dialog before a status change or a remove (D209, D210).
// Modal, focus on 'Cancel', reachable by keyboard; Cancel, Escape and closing change nothing.
import { ref, watch, nextTick } from 'vue'

const props = defineProps<{
  open: boolean
  title: string
  text: string
  confirmLabel?: string
  cancelLabel?: string
}>()
const emit = defineEmits<{ confirm: []; cancel: [] }>()

const cancelButton = ref<HTMLButtonElement | null>(null)
const dialog = ref<HTMLDivElement | null>(null)

watch(
  () => props.open,
  async (open) => {
    if (open) {
      await nextTick()
      cancelButton.value?.focus()
    }
  }
)

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    event.preventDefault()
    emit('cancel')
  }
  if (event.key === 'Tab' && dialog.value) {
    // Keep the focus inside the modal between the two buttons.
    const focusable = dialog.value.querySelectorAll('button')
    const first = focusable[0] as HTMLButtonElement
    const last = focusable[focusable.length - 1] as HTMLButtonElement
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault()
      last.focus()
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault()
      first.focus()
    }
  }
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="fixed inset-0 z-50 flex items-center justify-center bg-black/40"
      @click.self="emit('cancel')"
      @keydown="onKeydown"
    >
      <div
        ref="dialog"
        role="dialog"
        aria-modal="true"
        :aria-label="title"
        class="bg-white rounded shadow-lg p-6 w-full max-w-md"
      >
        <h2 class="text-lg font-semibold mb-2">{{ title }}</h2>
        <p class="mb-6">{{ text }}</p>
        <div class="flex justify-end gap-3">
          <button
            type="button"
            class="px-4 py-2 border border-gray-400 rounded bg-gray-100 hover:bg-gray-200"
            @click="emit('confirm')"
          >
            {{ confirmLabel || 'Confirm' }}
          </button>
          <button
            ref="cancelButton"
            type="button"
            class="px-4 py-2 border border-gray-400 rounded hover:bg-gray-100"
            @click="emit('cancel')"
          >
            {{ cancelLabel || 'Cancel' }}
          </button>
        </div>
      </div>
    </div>
  </Teleport>
</template>
