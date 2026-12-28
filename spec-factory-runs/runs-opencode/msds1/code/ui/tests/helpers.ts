import { mount, type MountingOptions } from '@vue/test-utils';
import PrimeVue from 'primevue/config';
import { createMemoryHistory, createRouter, type Router } from 'vue-router';
import { defineComponent, h, type Component } from 'vue';
import type { VueWrapper } from '@vue/test-utils';

export const ButtonStub = defineComponent({
  props: {
    label: { type: String, default: '' },
    disabled: { type: Boolean, default: false },
    type: { type: String, default: 'button' },
    ariaLabel: { type: String, default: undefined },
    autofocus: { type: Boolean, default: false },
  },
  emits: ['click'],
  setup(props, { emit, slots, attrs }) {
    return () =>
      h(
        'button',
        {
          ...attrs,
          type: props.type,
          disabled: props.disabled,
          'aria-label': props.ariaLabel,
          autofocus: props.autofocus ? '' : undefined,
          onClick: (event: MouseEvent) => emit('click', event),
        },
        [props.label, slots.default ? slots.default() : undefined],
      );
  },
});

export const DialogStub = defineComponent({
  props: {
    visible: { type: Boolean, default: false },
    header: { type: String, default: '' },
    modal: { type: Boolean, default: false },
    closable: { type: Boolean, default: false },
    closeOnEscape: { type: Boolean, default: false },
    dismissableMask: { type: Boolean, default: false },
  },
  emits: ['update:visible', 'show'],
  setup(props, { slots }) {
    return () => {
      if (!props.visible) {
        return null;
      }
      const cancel = slots.footer ? slots.footer() : undefined;
      return h('div', { role: 'dialog', 'aria-label': props.header }, [
        h('h2', props.header),
        slots.default ? slots.default() : undefined,
        cancel,
      ]);
    };
  },
});

export const MenuStub = defineComponent({
  props: { model: { type: Array, default: () => [] }, popup: { type: Boolean, default: false } },
  setup(_props, { expose }) {
    expose({ toggle: () => undefined });
    return () => null;
  },
});

export function makeRouter(component: Component, path: string): Router {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/vocabularies', component: { template: '<div />' } },
      { path: '/vocabularies/new', component: { template: '<div />' } },
      { path: '/vocabularies/:name', component },
      { path: '/vocabularies/:name/versions/new', component: { template: '<div />' } },
      { path: '/vocabularies/:name/versions/:version', component },
      { path: '/external-vocabularies', component: { template: '<div />' } },
      { path: '/external-vocabularies/new', component: { template: '<div />' } },
      { path: '/auth/callback', component },
    ],
  });
  void router.push(path);
  return router;
}

export async function mountWithRouter(
  component: Component,
  path: string,
  options: MountingOptions<any> = {},
): Promise<{ wrapper: VueWrapper<any>; router: Router }> {
  const router = makeRouter(component, path);
  await router.isReady();
  const globalOptions = options.global ?? {};
  const stubs = {
    Button: ButtonStub,
    Dialog: DialogStub,
    Menu: MenuStub,
    ...(globalOptions.stubs ?? {}),
  };
  const wrapper = mount(component, {
    ...options,
    global: {
      ...globalOptions,
      plugins: [PrimeVue, router, ...(globalOptions.plugins ?? [])],
      stubs,
    },
  });
  await flushPromises();
  return { wrapper, router };
}

export async function flushPromises(): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, 0));
}
