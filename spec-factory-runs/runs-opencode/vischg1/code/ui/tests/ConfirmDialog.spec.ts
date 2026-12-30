import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import { afterEach, describe, expect, it } from 'vitest';
import { nextTick } from 'vue';
import ConfirmDialog from '@/components/ConfirmDialog.vue';

enableAutoUnmount(afterEach);

describe('ConfirmDialog (D209)', () => {
  it('renders nothing when closed', () => {
    const wrapper = mount(ConfirmDialog, {
      props: { open: false, title: 'Update vocabulary status', text: 'Do you want?' },
    });
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false);
  });

  it('shows the title, the text and the Confirm and Cancel buttons', () => {
    const wrapper = mount(ConfirmDialog, {
      props: {
        open: true,
        title: 'Update vocabulary status',
        text: "Do you want to deprecate 'Health'?",
      },
    });
    const dialog = wrapper.find('[role="dialog"]');
    expect(dialog.exists()).toBe(true);
    expect(dialog.attributes('aria-modal')).toBe('true');
    expect(dialog.attributes('aria-label')).toBe('Update vocabulary status');
    expect(wrapper.text()).toContain("Do you want to deprecate 'Health'?");
    expect(wrapper.text()).toContain('Confirm');
    expect(wrapper.text()).toContain('Cancel');
  });

  it('puts the focus on Cancel when it opens', async () => {
    const wrapper = mount(ConfirmDialog, {
      attachTo: document.body,
      props: { open: false, title: 't', text: 'x' },
    });
    await wrapper.setProps({ open: true });
    await nextTick();
    await flushPromises();
    expect(document.activeElement?.textContent).toBe('Cancel');
  });

  it('emits confirm and cancel from the buttons', async () => {
    const wrapper = mount(ConfirmDialog, {
      props: { open: true, title: 't', text: 'x' },
    });
    const buttons = wrapper.findAll('button');
    await buttons.find((button) => button.text() === 'Confirm')?.trigger('click');
    await buttons.find((button) => button.text() === 'Cancel')?.trigger('click');
    expect(wrapper.emitted('confirm')).toHaveLength(1);
    expect(wrapper.emitted('cancel')).toHaveLength(1);
  });

  it('dismisses with the Close button and sends nothing itself (D209)', async () => {
    // D209 lists 'closing the dialog' next to Cancel and Escape as a dismiss way
    // that changes nothing and sends no request; the close control is named
    // 'Close' (its name is free per D177).
    const wrapper = mount(ConfirmDialog, {
      props: { open: true, title: 'Update vocabulary status', text: 'x' },
    });
    const close = wrapper.find('button[aria-label="Close"]');
    expect(close.exists()).toBe(true);
    await close.trigger('click');
    expect(wrapper.emitted('cancel')).toHaveLength(1);
    expect(wrapper.emitted('confirm')).toBeUndefined();
  });

  it('emits cancel on Escape and on a click on the mask, and sends nothing itself', async () => {
    const wrapper = mount(ConfirmDialog, {
      attachTo: document.body,
      props: { open: true, title: 't', text: 'x' },
    });
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    await wrapper.find('[data-testid="dialog-mask"]').trigger('click');
    expect(wrapper.emitted('cancel')).toHaveLength(2);
    expect(wrapper.emitted('confirm')).toBeUndefined();
  });
});
