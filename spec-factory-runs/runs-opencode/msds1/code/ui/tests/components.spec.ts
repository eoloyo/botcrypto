import { describe, expect, it } from 'vitest';
import { nextTick } from 'vue';
import { mount } from '@vue/test-utils';
import { defineComponent, h } from 'vue';
import ProblemAlert from '../src/components/ProblemAlert.vue';
import ValidationReport from '../src/components/ValidationReport.vue';
import ValidationWarnings from '../src/components/ValidationWarnings.vue';
import SortableHeader from '../src/components/SortableHeader.vue';
import PaginationControls from '../src/components/PaginationControls.vue';
import ConfirmDialog from '../src/components/ConfirmDialog.vue';
import ActionsMenu from '../src/components/ActionsMenu.vue';
import { ButtonStub, DialogStub } from './helpers';

describe('ProblemAlert', () => {
  it('renders the view text and a different detail', () => {
    const wrapper = mount(ProblemAlert, {
      props: {
        view: { kind: 'alert', text: 'Something went wrong.', detail: 'Store down' },
      },
    });
    expect(wrapper.get('[role="alert"]').text()).toContain('Something went wrong.');
    expect(wrapper.get('[role="alert"]').text()).toContain('Store down');
  });

  it('renders nothing without a view or text', () => {
    expect(
      mount(ProblemAlert, { props: { view: null } })
        .find('[role="alert"]')
        .exists(),
    ).toBe(false);
    expect(
      mount(ProblemAlert, { props: { view: { kind: 'alert', text: '' } } })
        .find('[role="alert"]')
        .exists(),
    ).toBe(false);
  });
});

describe('ValidationReport', () => {
  it('shows the count, each issue with location and truncation', () => {
    const wrapper = mount(ValidationReport, {
      props: {
        issues: [
          { detail: 'Encountered invalid Turtle syntax', location: 'line 1, column 2' },
          { detail: 'Literal value for object property' },
        ],
        truncated: true,
      },
    });
    expect(wrapper.text()).toContain('2 errors found');
    expect(wrapper.text()).toContain('Encountered invalid Turtle syntax (line 1, column 2)');
    expect(wrapper.text()).toContain('Literal value for object property');
    expect(wrapper.text()).toContain('The report was truncated to the first 1000 errors.');
  });

  it('uses the singular count', () => {
    const wrapper = mount(ValidationReport, { props: { issues: [{ detail: 'one' }] } });
    expect(wrapper.text()).toContain('1 error found');
    expect(wrapper.text()).not.toContain('truncated');
  });
});

describe('ValidationWarnings', () => {
  it('shows warnings with locations and hides when empty', () => {
    const wrapper = mount(ValidationWarnings, {
      props: { warnings: [{ description: 'External reference skipped', location: 'line 3' }] },
    });
    expect(wrapper.text()).toContain('1 warning found');
    expect(wrapper.text()).toContain('External reference skipped (line 3)');
    expect(mount(ValidationWarnings, { props: { warnings: [] } }).text()).toBe('');
  });
});

describe('SortableHeader', () => {
  it('reports aria-sort and toggles direction on click', async () => {
    const asc = mount(SortableHeader, {
      props: { label: 'Name', sortKey: 'name', currentSort: 'name' },
    });
    expect(asc.get('th').attributes('aria-sort')).toBe('ascending');
    expect(asc.text()).toContain('Name');
    await asc.get('button').trigger('click');
    expect(asc.emitted('sort')?.[0]).toEqual(['-name']);

    const desc = mount(SortableHeader, {
      props: { label: 'Name', sortKey: 'name', currentSort: '-name' },
    });
    expect(desc.get('th').attributes('aria-sort')).toBe('descending');
    expect(desc.text()).toContain('\u25bc');
    await desc.get('button').trigger('click');
    expect(desc.emitted('sort')?.[0]).toEqual(['name']);

    const none = mount(SortableHeader, {
      props: { label: 'Name', sortKey: 'name', currentSort: 'status' },
    });
    expect(none.get('th').attributes('aria-sort')).toBe('none');
  });
});

describe('PaginationControls', () => {
  it('disables ends and emits navigation', async () => {
    const first = mount(PaginationControls, { props: { page: 1, totalPages: 3 } });
    expect(first.text()).toContain('Page 1 of 3');
    expect(first.get('button:first-of-type').attributes('disabled')).toBeDefined();
    await first.get('button:last-of-type').trigger('click');
    expect(first.emitted('next')).toHaveLength(1);

    const last = mount(PaginationControls, { props: { page: 3, totalPages: 3 } });
    expect(last.get('button:last-of-type').attributes('disabled')).toBeDefined();
    await last.get('button:first-of-type').trigger('click');
    expect(last.emitted('previous')).toHaveLength(1);
  });
});

describe('ConfirmDialog', () => {
  it('shows title and text and emits cancel and confirm', async () => {
    const wrapper = mount(ConfirmDialog, {
      props: { visible: true, title: 'Update vocabulary status', text: 'Are you sure?' },
      global: { stubs: { Button: ButtonStub, Dialog: DialogStub } },
    });
    expect(wrapper.get('[role="dialog"]').text()).toContain('Update vocabulary status');
    expect(wrapper.text()).toContain('Are you sure?');
    const buttons = wrapper.findAll('button');
    await buttons[0].trigger('click');
    await buttons[1].trigger('click');
    expect(wrapper.emitted('cancel')).toHaveLength(1);
    expect(wrapper.emitted('confirm')).toHaveLength(1);
  });

  it('marks Cancel for autofocus and focuses it when the dialog shows', async () => {
    const wrapper = mount(ConfirmDialog, {
      attachTo: document.body,
      props: { visible: true, title: 'Update vocabulary status', text: 'Are you sure?' },
      global: { stubs: { Button: ButtonStub, Dialog: DialogStub } },
    });
    const cancel = wrapper.get('button[data-cancel="true"]');
    expect(cancel.attributes('autofocus')).toBeDefined();
    wrapper.findComponent(DialogStub).vm.$emit('show');
    await nextTick();
    await new Promise((resolve) => setTimeout(resolve, 5));
    expect(document.activeElement?.textContent).toBe('Cancel');
    wrapper.unmount();
  });

  it('emits cancel when the dialog asks to close', () => {
    const wrapper = mount(ConfirmDialog, {
      props: { visible: true, title: 'T', text: 'X' },
      global: { stubs: { Button: ButtonStub, Dialog: DialogStub } },
    });
    wrapper.findComponent(DialogStub).vm.$emit('update:visible', false);
    expect(wrapper.emitted('cancel')).toHaveLength(1);
  });
});

describe('ActionsMenu', () => {
  it('renders one button per action and emits the selected key', async () => {
    const MenuStub = defineComponent({
      props: { model: { type: Array, default: () => [] }, popup: { type: Boolean } },
      setup(props, { expose }) {
        expose({ toggle: () => undefined });
        return () =>
          h(
            'div',
            { class: 'menu-stub' },
            (props.model as Array<{ label: string; command: () => void }>).map((item) =>
              h('button', { onClick: item.command }, item.label),
            ),
          );
      },
    });
    const wrapper = mount(ActionsMenu, {
      props: {
        buttonLabel: 'Actions for Alpha',
        actions: [
          { key: 'view', label: 'View vocabulary details' },
          { key: 'download', label: 'Download vocabulary' },
        ],
      },
      global: { stubs: { Button: ButtonStub, Menu: MenuStub } },
    });
    expect(wrapper.get('button').attributes('aria-label')).toBe('Actions for Alpha');
    const menuButtons = wrapper.findAll('.menu-stub button');
    await menuButtons[1].trigger('click');
    expect(wrapper.emitted('action')?.[0]).toEqual(['download']);
  });
});
