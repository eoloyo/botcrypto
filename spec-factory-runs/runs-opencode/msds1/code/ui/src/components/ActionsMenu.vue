<script setup lang="ts">
import { computed, ref } from 'vue';
import Button from 'primevue/button';
import Menu from 'primevue/menu';

export interface ActionItem {
  key: string;
  label: string;
}

const props = defineProps<{ buttonLabel: string; actions: ActionItem[] }>();
const emit = defineEmits<{ (e: 'action', key: string): void }>();
const menu = ref<InstanceType<typeof Menu> | null>(null);

const model = computed(() =>
  props.actions.map((action) => ({
    label: action.label,
    command: () => emit('action', action.key),
  })),
);

function toggle(event: Event) {
  menu.value?.toggle(event);
}
</script>

<template>
  <div class="relative inline-block">
    <Button
      :aria-label="buttonLabel"
      class="btn"
      type="button"
      aria-haspopup="menu"
      @click="toggle"
    >
      <span aria-hidden="true">&#8942;</span>
    </Button>
    <Menu ref="menu" :model="model" popup />
  </div>
</template>
