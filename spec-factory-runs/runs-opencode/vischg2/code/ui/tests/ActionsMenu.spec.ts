import { enableAutoUnmount, mount } from '@vue/test-utils';
import { afterEach, describe, expect, it } from 'vitest';
import { nextTick } from 'vue';
import ActionsMenu from '@/components/ActionsMenu.vue';

enableAutoUnmount(afterEach);

const items = [
  { label: 'View vocabulary details', action: () => {} },
  { label: 'History', action: () => {} },
  { label: 'Deprecate', action: () => {} },
];

function mountMenu() {
  return mount(ActionsMenu, {
    attachTo: document.body,
    props: { label: 'Alpha', items },
  });
}

async function openWithKey(wrapper: ReturnType<typeof mountMenu>, key: string) {
  const button = wrapper.find('button[aria-label="Actions for Alpha"]');
  await button.trigger('keydown', { key });
  await nextTick();
  await nextTick();
}

describe('ActionsMenu (D75, Q6)', () => {
  it('opens with Enter and lists the items as menuitems', async () => {
    const wrapper = mountMenu();
    const button = wrapper.find('button[aria-label="Actions for Alpha"]');
    await button.trigger('click');
    expect(wrapper.find('[role="menu"]').exists()).toBe(true);
    const menuitems = wrapper.findAll('[role="menuitem"]');
    expect(menuitems.map((item) => item.text())).toEqual([
      'View vocabulary details',
      'History',
      'Deprecate',
    ]);
  });

  it('opens with ArrowDown and focuses the first item (Q6)', async () => {
    const wrapper = mountMenu();
    await openWithKey(wrapper, 'ArrowDown');
    expect(wrapper.find('[role="menu"]').exists()).toBe(true);
    expect(document.activeElement?.textContent).toBe('View vocabulary details');
  });

  it('opens with ArrowUp and focuses the last item (Q6)', async () => {
    const wrapper = mountMenu();
    await openWithKey(wrapper, 'ArrowUp');
    expect(document.activeElement?.textContent).toBe('Deprecate');
  });

  it('moves through the items with the arrow keys and wraps around (Q6)', async () => {
    const wrapper = mountMenu();
    await openWithKey(wrapper, 'ArrowDown');
    const menu = wrapper.find('[role="menu"]');
    await menu.trigger('keydown', { key: 'ArrowDown' });
    await nextTick();
    expect(document.activeElement?.textContent).toBe('History');
    await menu.trigger('keydown', { key: 'ArrowDown' });
    await nextTick();
    expect(document.activeElement?.textContent).toBe('Deprecate');
    // Wrap-around: the next ArrowDown returns to the first item.
    await menu.trigger('keydown', { key: 'ArrowDown' });
    await nextTick();
    expect(document.activeElement?.textContent).toBe('View vocabulary details');
    await menu.trigger('keydown', { key: 'ArrowUp' });
    await nextTick();
    expect(document.activeElement?.textContent).toBe('Deprecate');
  });

  it('jumps with Home and End (Q6)', async () => {
    const wrapper = mountMenu();
    await openWithKey(wrapper, 'ArrowDown');
    const menu = wrapper.find('[role="menu"]');
    await menu.trigger('keydown', { key: 'End' });
    await nextTick();
    expect(document.activeElement?.textContent).toBe('Deprecate');
    await menu.trigger('keydown', { key: 'Home' });
    await nextTick();
    expect(document.activeElement?.textContent).toBe('View vocabulary details');
  });

  it('jumps with Home and End from the button while the menu is open (Q6)', async () => {
    const wrapper = mountMenu();
    const button = wrapper.find('button[aria-label="Actions for Alpha"]');
    await button.trigger('click');
    await nextTick();
    await button.trigger('keydown', { key: 'End' });
    await nextTick();
    await nextTick();
    expect(document.activeElement?.textContent).toBe('Deprecate');
    await button.trigger('keydown', { key: 'Home' });
    await nextTick();
    await nextTick();
    expect(document.activeElement?.textContent).toBe('View vocabulary details');
  });

  it('runs the action of the focused item on Enter and closes (Q6)', async () => {
    let chosen = '';
    const wrapper = mount(ActionsMenu, {
      attachTo: document.body,
      props: {
        label: 'Alpha',
        items: items.map((item) => ({
          label: item.label,
          action: () => {
            chosen = item.label;
          },
        })),
      },
    });
    await openWithKey(wrapper, 'ArrowDown');
    const menu = wrapper.find('[role="menu"]');
    await menu.trigger('keydown', { key: 'ArrowDown' });
    await nextTick();
    await menu.trigger('keydown', { key: 'ArrowDown' });
    await nextTick();
    // Enter on a focused item is a native button click.
    (document.activeElement as HTMLElement).click();
    await nextTick();
    expect(chosen).toBe('Deprecate');
    expect(wrapper.find('[role="menu"]').exists()).toBe(false);
  });

  it('closes with Escape and returns the focus to the button (Q6)', async () => {
    const wrapper = mountMenu();
    await openWithKey(wrapper, 'ArrowDown');
    const menu = wrapper.find('[role="menu"]');
    await menu.trigger('keydown', { key: 'Escape' });
    await nextTick();
    expect(wrapper.find('[role="menu"]').exists()).toBe(false);
    expect(document.activeElement?.getAttribute('aria-label')).toBe('Actions for Alpha');
  });
});
