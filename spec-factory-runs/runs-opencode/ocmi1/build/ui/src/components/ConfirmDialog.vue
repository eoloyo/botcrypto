<script setup lang="ts">
import { nextTick, ref, watch } from "vue";

const props = defineProps<{
  open: boolean;
  title: string;
  text: string;
}>();
const emit = defineEmits<{ confirm: []; cancel: [] }>();
const dialog = ref<HTMLElement>();
const cancelButton = ref<HTMLButtonElement>();
let previousFocus: HTMLElement | undefined;

watch(
  () => props.open,
  async (open) => {
    if (open) {
      previousFocus = document.activeElement as HTMLElement;
      await nextTick();
      cancelButton.value?.focus();
    } else {
      previousFocus?.focus();
    }
  },
);

function keydown(event: KeyboardEvent): void {
  if (!props.open) return;
  if (event.key === "Escape") {
    event.preventDefault();
    emit("cancel");
    return;
  }
  if (event.key !== "Tab" || !dialog.value) return;
  const buttons = Array.from(dialog.value.querySelectorAll("button"));
  const first = buttons[0];
  const last = buttons[buttons.length - 1];
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault();
    last?.focus();
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault();
    first?.focus();
  }
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="dialog-backdrop"
      @click.self="emit('cancel')"
      @keydown="keydown"
    >
      <section
        ref="dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="dialog-title"
        aria-describedby="dialog-text"
        class="dialog"
      >
        <h2 id="dialog-title">{{ title }}</h2>
        <button type="button" aria-label="Close dialog" @click="emit('cancel')">
          ×
        </button>
        <p id="dialog-text">{{ text }}</p>
        <div class="actions">
          <button type="button" @click="emit('confirm')">Confirm</button>
          <button ref="cancelButton" type="button" @click="emit('cancel')">
            Cancel
          </button>
        </div>
      </section>
    </div>
  </Teleport>
</template>
