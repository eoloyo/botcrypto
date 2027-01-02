<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';

// The confirmation dialog of D209: a modal with focus on 'Cancel'; Cancel, Escape
// and closing the dialog change nothing and send no request.
const props = withDefaults(
  defineProps<{
    open: boolean;
    title: string;
    text: string;
    confirmLabel?: string;
    cancelLabel?: string;
  }>(),
  { confirmLabel: 'Confirm', cancelLabel: 'Cancel' },
);

const emit = defineEmits<{ confirm: []; cancel: [] }>();

const dialog = ref<HTMLDivElement | null>(null);
const cancelButton = ref<HTMLButtonElement | null>(null);

watch(
  () => props.open,
  async (open) => {
    if (open) {
      document.addEventListener('keydown', onKeydown);
      // Wait for the dialog to render, then put the focus on 'Cancel' (D209).
      await nextTick();
      cancelButton.value?.focus();
    } else {
      document.removeEventListener('keydown', onKeydown);
    }
  },
  { immediate: true },
);

onBeforeUnmount(() => {
  document.removeEventListener('keydown', onKeydown);
});

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') {
    event.preventDefault();
    emit('cancel');
  } else if (event.key === 'Tab') {
    trapFocus(event);
  }
}

function trapFocus(event: KeyboardEvent): void {
  const root = dialog.value;
  if (!root) return;
  const focusable = Array.from(root.querySelectorAll<HTMLButtonElement>('button')).filter(
    (element) => !element.disabled,
  );
  if (focusable.length === 0) return;
  const first = focusable[0];
  const last = focusable[focusable.length - 1];
  const active = document.activeElement;
  if (event.shiftKey && active === first) {
    event.preventDefault();
    last.focus();
  } else if (!event.shiftKey && active === last) {
    event.preventDefault();
    first.focus();
  }
}
</script>

<template>
  <div v-if="open" class="fixed inset-0 z-50 flex items-center justify-center">
    <div
      class="absolute inset-0 bg-black/50"
      data-testid="dialog-mask"
      @click="emit('cancel')"
    ></div>
    <div
      ref="dialog"
      role="dialog"
      aria-modal="true"
      :aria-label="title"
      class="relative z-10 w-full max-w-md rounded bg-white p-6 shadow-lg"
    >
      <div class="mb-2 flex items-start justify-between gap-2">
        <h2 class="text-lg font-semibold">{{ title }}</h2>
        <!-- D209 lists 'closing the dialog' next to Cancel and Escape as a way to
             dismiss without a request; no decision fixes its name (D177), so the
             button is named 'Close'. The focus at open stays on 'Cancel' (D209). -->
        <button
          type="button"
          aria-label="Close"
          class="rounded px-2 py-1 text-lg leading-none text-gray-600 hover:bg-gray-100"
          @click="emit('cancel')"
        >
          &times;
        </button>
      </div>
      <p class="mb-4">{{ text }}</p>
      <div class="flex justify-end gap-2">
        <button
          ref="cancelButton"
          type="button"
          class="rounded border border-gray-400 px-4 py-2 hover:bg-gray-100"
          @click="emit('cancel')"
        >
          {{ cancelLabel }}
        </button>
        <button
          type="button"
          class="rounded bg-blue-700 px-4 py-2 text-white hover:bg-blue-800"
          @click="emit('confirm')"
        >
          {{ confirmLabel }}
        </button>
      </div>
    </div>
  </div>
</template>
