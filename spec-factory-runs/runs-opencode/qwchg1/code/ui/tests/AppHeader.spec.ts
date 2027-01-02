import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import AppHeader from '@/components/AppHeader.vue';
import { logout, resetAuth } from './authMock';
import { mountView } from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));

enableAutoUnmount(afterEach);

describe('AppHeader', () => {
  beforeEach(() => {
    resetAuth();
  });

  it('shows the menu items Vocabularies and External vocabularies in this order (D210)', async () => {
    const { wrapper } = await mountView(AppHeader, { route: '/vocabularies' });
    await flushPromises();
    const links = wrapper.findAll('nav a').map((link) => link.text());
    expect(links).toEqual(['Vocabularies', 'External vocabularies']);
  });

  it('shows the user name and logs out', async () => {
    const { wrapper } = await mountView(AppHeader, { route: '/vocabularies' });
    await flushPromises();
    expect(wrapper.text()).toContain('ga-admin');
    const button = wrapper.findAll('button').find((candidate) => candidate.text() === 'Log out');
    expect(button).toBeDefined();
    await button?.trigger('click');
    expect(logout).toHaveBeenCalledTimes(1);
  });
});
