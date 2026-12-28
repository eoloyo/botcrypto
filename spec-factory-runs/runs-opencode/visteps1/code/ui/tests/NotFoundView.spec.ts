import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, describe, expect, it } from 'vitest';
import NotFoundView from '@/views/NotFoundView.vue';
import { mountView } from './helpers';

enableAutoUnmount(afterEach);

describe('NotFoundView', () => {
  it('shows the not-found message with a link back to the list', async () => {
    const { wrapper } = await mountView(NotFoundView, { route: '/does-not-exist' });
    await flushPromises();
    expect(wrapper.text()).toContain('The page was not found.');
    expect(wrapper.find('a[href="/vocabularies"]').exists()).toBe(true);
  });
});
