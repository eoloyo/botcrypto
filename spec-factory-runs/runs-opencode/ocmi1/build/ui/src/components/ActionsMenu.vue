<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from "vue";

export interface ActionItem {
  label: string;
  value: string;
}

const props = defineProps<{ label: string; items: ActionItem[] }>();
const emit = defineEmits<{ select: [value: string] }>();
const open = ref(false);
const root = ref<HTMLElement>();

function select(value: string): void {
  open.value = false;
  emit("select", value);
}

function keydown(event: KeyboardEvent): void {
  if (event.key === "Escape") {
    open.value = false;
  }
  if (event.key === "ArrowDown" || event.key === "ArrowUp") {
    event.preventDefault();
    open.value = true;
    const buttons =
      root.value?.querySelectorAll<HTMLButtonElement>("[role='menuitem']");
    const index = event.key === "ArrowDown" ? 0 : (buttons?.length || 1) - 1;
    buttons?.[index]?.focus();
  }
}

function outside(event: MouseEvent): void {
  if (open.value && root.value && !root.value.contains(event.target as Node)) {
    open.value = false;
  }
}

onMounted(() => document.addEventListener("click", outside));
onBeforeUnmount(() => document.removeEventListener("click", outside));
</script>

<template>
  <div ref="root" class="menu" @keydown="keydown">
    <button
      type="button"
      :aria-label="props.label"
      aria-haspopup="menu"
      :aria-expanded="open"
      @click="open = !open"
    >
      Actions
    </button>
    <div v-if="open" role="menu" :aria-label="props.label" class="menu-items">
      <button
        v-for="item in props.items"
        :key="item.value"
        type="button"
        role="menuitem"
        @click="select(item.value)"
      >
        {{ item.label }}
      </button>
    </div>
  </div>
</template>
