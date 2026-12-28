import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mountWithRouter } from './helpers';

const mocks = vi.hoisted(() => ({ completeLogin: vi.fn() }));

vi.mock('../src/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth')>();
  return { ...actual, completeLogin: mocks.completeLogin };
});

import CallbackView from '../src/views/CallbackView.vue';

describe('CallbackView', () => {
  beforeEach(() => vi.clearAllMocks());

  it('completes sign in and replaces the route', async () => {
    mocks.completeLogin.mockResolvedValue('/vocabularies');
    const { wrapper, router } = await mountWithRouter(CallbackView, '/auth/callback');
    expect(mocks.completeLogin).toHaveBeenCalledOnce();
    expect(router.currentRoute.value.path).toBe('/vocabularies');
    expect(wrapper.text()).not.toContain('Sign in could not be completed');
  });

  it('shows the error message when sign in fails', async () => {
    mocks.completeLogin.mockRejectedValue(new Error('cancel'));
    const { wrapper } = await mountWithRouter(CallbackView, '/auth/callback');
    expect(wrapper.text()).toContain('Sign in could not be completed. Try again.');
  });
});
