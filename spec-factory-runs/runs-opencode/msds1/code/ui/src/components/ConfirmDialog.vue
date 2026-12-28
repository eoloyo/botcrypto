<script setup lang="ts">
import { nextTick } from 'vue';
import Button from 'primevue/button';
import Dialog from 'primevue/dialog';

defineProps<{ visible: boolean; title: string; text: string }>();
const emit = defineEmits<{
  (e: 'confirm'): void;
  (e: 'cancel'): void;
}>();

function onVisibleChange(value: boolean) {
  if (!value) {
    emit('cancel');
  }
}

function focusCancel() {
  void nextTick(() => {
    const dialog = document.querySelector('[role="dialog"]');
    const button = dialog?.querySelector('button[data-cancel="true"]') as HTMLButtonElement | null;
    button?.focus();
    window.setTimeout(() => {
      if (document.querySelector('[role="dialog"]')) {
        button?.focus();
      }
    }, 0);
  });
}
</script>

<template>
  <Dialog
    :visible="visible"
    modal
    :header="title"
    :closable="true"
    :close-on-escape="true"
    :dismissable-mask="false"
    :pt="{
      root: 'fixed inset-0 z-50 flex items-center justify-center bg-black/40',
      content: 'bg-white rounded-lg shadow-xl p-4 w-full max-w-md',
    }"
    @update:visible="onVisibleChange"
    @show="focusCancel"
  >
    <p class="mb-4">{{ text }}</p>
    <template #footer>
      <div class="flex justify-end gap-2">
        <Button
          label="Cancel"
          autofocus
          data-cancel="true"
          class="btn"
          type="button"
          @click="emit('cancel')"
        />
        <Button label="Confirm" class="btn btn-primary" type="button" @click="emit('confirm')" />
      </div>
    </template>
  </Dialog>
</template>
