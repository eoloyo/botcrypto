<template>
  <dialog
    ref="dialogRef"
    class="w-full max-w-md rounded-lg border border-slate-200 bg-white p-5 shadow-xl"
    :aria-labelledby="titleId"
    aria-modal="true"
    @cancel.prevent="cancel"
    @close="onNativeClose"
  >
    <h2 :id="titleId" class="text-lg font-semibold text-slate-900">{{ title }}</h2>
    <p class="mt-2 text-sm text-slate-700">{{ message }}</p>
    <div class="mt-5 flex justify-end gap-2">
      <button ref="cancelButton" type="button" class="btn" data-cancel @click="cancel">
        Cancel
      </button>
      <button type="button" class="btn-primary" @click="confirm">Confirm</button>
    </div>
  </dialog>
</template>

<script setup lang="ts">
import { nextTick, ref, useId, watch } from 'vue'

const props = defineProps<{
  open: boolean
  title: string
  message: string
}>()

const emit = defineEmits<{ (event: 'confirm'): void; (event: 'cancel'): void }>()

const titleId = useId()
const dialogRef = ref<HTMLDialogElement | null>(null)
const cancelButton = ref<HTMLButtonElement | null>(null)
let suppressCloseEvent = false

function openDialog(): void {
  const dialog = dialogRef.value
  if (!dialog) return
  if (!dialog.open) {
    if (typeof dialog.showModal === 'function') dialog.showModal()
    else dialog.setAttribute('open', '')
  }
  nextTick(() => cancelButton.value?.focus())
}

function closeDialog(): void {
  const dialog = dialogRef.value
  if (!dialog) return
  suppressCloseEvent = true
  if (typeof dialog.close === 'function') dialog.close()
  else dialog.removeAttribute('open')
  suppressCloseEvent = false
}

watch(
  () => props.open,
  (value) => {
    if (value) openDialog()
    else closeDialog()
  },
  { immediate: true },
)

function cancel(): void {
  closeDialog()
  emit('cancel')
}

function confirm(): void {
  closeDialog()
  emit('confirm')
}

function onNativeClose(): void {
  if (!suppressCloseEvent && props.open) emit('cancel')
}
</script>
