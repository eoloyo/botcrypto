import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mountWithRouter } from './helpers';

const mocks = vi.hoisted(() => ({
  listVocabularies: vi.fn(),
  patchVocabularyStatus: vi.fn(),
  downloadVocabularyContent: vi.fn(),
  saveBlob: vi.fn(),
  isAdmin: vi.fn(() => true),
}));

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>();
  return {
    ...actual,
    listVocabularies: mocks.listVocabularies,
    patchVocabularyStatus: mocks.patchVocabularyStatus,
    downloadVocabularyContent: mocks.downloadVocabularyContent,
    saveBlob: mocks.saveBlob,
  };
});

vi.mock('../src/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth')>();
  return { ...actual, isAdmin: () => mocks.isAdmin() };
});

import VocabularyListView from '../src/views/VocabularyListView.vue';
import ActionsMenu from '../src/components/ActionsMenu.vue';
import ConfirmDialog from '../src/components/ConfirmDialog.vue';
import { ApiError } from '../src/api';
import { clearFlash, flash } from '../src/flash';

const vocab = {
  href: '/v1/vocabularies/Alpha',
  contentHref: '/v1/content/Alpha',
  name: 'Alpha',
  version: 2,
  description: 'First vocabulary',
  status: 'ACTIVE' as 'ACTIVE' | 'DEPRECATED',
  createdBy: 'admin@example.org',
  creationDate: '2026-11-20T10:15:00Z',
  lastUpdateDate: '2026-11-21T11:30:00Z',
};

function page(items = [vocab], total = items.length, totalPages = 1) {
  return { page: 1, totalPages, total, pageSize: 20, items };
}

describe('VocabularyListView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.isAdmin.mockReturnValue(true);
    clearFlash();
  });

  it('renders rows, actions, dates and empty state for an admin', async () => {
    mocks.listVocabularies.mockResolvedValue(page());
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    expect(wrapper.text()).toContain('Vocabularies');
    expect(wrapper.text()).toContain('Alpha');
    expect(wrapper.text()).toContain('Active');
    expect(wrapper.text()).toContain('2026-11-20 10:15 UTC');
    expect(wrapper.text()).toContain('2026-11-21 11:30 UTC');
    expect(wrapper.text()).toContain('New Vocabulary +');
    expect(wrapper.findComponent(ActionsMenu).exists()).toBe(true);
  });

  it('shows the empty state without paging controls', async () => {
    mocks.listVocabularies.mockResolvedValue(page([], 0, 0));
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    expect(wrapper.text()).toContain('No vocabularies found.');
    expect(wrapper.text()).not.toContain('Page 1 of');
  });

  it('hides admin actions from a viewer and marks deprecated rows with the D36 warning', async () => {
    mocks.isAdmin.mockReturnValue(false);
    mocks.listVocabularies.mockResolvedValue(page([{ ...vocab, status: 'DEPRECATED' }], 1, 1));
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    expect(wrapper.text()).not.toContain('New Vocabulary +');
    expect(wrapper.get('[role="img"]').attributes('aria-label')).toBe(
      'This vocabulary is deprecated. Its use is discouraged.',
    );
  });

  it('shows the D34 list error text and problem detail on load failure', async () => {
    mocks.listVocabularies.mockRejectedValue(
      new ApiError(503, {
        type: 'urn:problem-type:belgif:serviceUnavailable',
        title: 'Service Unavailable',
        status: 503,
        detail: 'The vocabulary store is not available.',
      }),
    );
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    expect(wrapper.text()).toContain('The vocabulary list could not be loaded.');
    expect(wrapper.text()).toContain('The vocabulary store is not available.');
  });

  it('renders a validation report for a 400 with issues', async () => {
    mocks.listVocabularies.mockRejectedValue(
      new ApiError(400, {
        type: 'urn:problem-type:belgif:badRequest',
        detail: 'The input message is incorrect',
        issues: [{ in: 'query', name: 'sort', detail: 'Unknown sort value' }],
      }),
    );
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    expect(wrapper.text()).toContain('1 error found');
    expect(wrapper.text()).toContain('Unknown sort value');
  });

  it('confirms a status change through the D209 dialog and shows the D60 success message', async () => {
    mocks.listVocabularies.mockResolvedValue(page());
    mocks.patchVocabularyStatus.mockResolvedValue({ ...vocab, status: 'DEPRECATED' });
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    wrapper.findComponent(ActionsMenu).vm.$emit('action', 'deprecate');
    await flushPromises();
    const dialog = wrapper.findComponent(ConfirmDialog);
    expect(dialog.props('title')).toBe('Update vocabulary status');
    expect(dialog.props('text')).toBe("Do you want to deprecate 'Alpha'?");
    dialog.vm.$emit('confirm');
    await flushPromises();
    expect(mocks.patchVocabularyStatus).toHaveBeenCalledWith('Alpha', 'DEPRECATED');
    expect(flash.success).toBe('Status of Alpha changed to Deprecated.');
    expect(wrapper.text()).toContain('Status of Alpha changed to Deprecated.');
  });

  it('cancelling the dialog sends no request', async () => {
    mocks.listVocabularies.mockResolvedValue(page());
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    wrapper.findComponent(ActionsMenu).vm.$emit('action', 'deprecate');
    await flushPromises();
    wrapper.findComponent(ConfirmDialog).vm.$emit('cancel');
    await flushPromises();
    expect(mocks.patchVocabularyStatus).not.toHaveBeenCalled();
  });

  it('shows the status change error text on a rejected PATCH', async () => {
    mocks.listVocabularies.mockResolvedValue(page());
    mocks.patchVocabularyStatus.mockRejectedValue(
      new ApiError(404, { type: 'urn:problem-type:belgif:resourceNotFound' }),
    );
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    wrapper.findComponent(ActionsMenu).vm.$emit('action', 'deprecate');
    await flushPromises();
    wrapper.findComponent(ConfirmDialog).vm.$emit('confirm');
    await flushPromises();
    expect(wrapper.text()).toContain('Vocabulary not found. The status was not changed.');
  });

  it('downloads content and handles a download error', async () => {
    mocks.listVocabularies.mockResolvedValue(page());
    mocks.downloadVocabularyContent.mockResolvedValue(new Blob(['x']));
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    wrapper.findComponent(ActionsMenu).vm.$emit('action', 'download');
    await flushPromises();
    expect(mocks.downloadVocabularyContent).toHaveBeenCalledWith('Alpha');
    expect(mocks.saveBlob).toHaveBeenCalledOnce();

    mocks.downloadVocabularyContent.mockRejectedValue(
      new ApiError(500, { type: 'urn:problem-type:belgif:internalServerError', detail: 'boom' }),
    );
    wrapper.findComponent(ActionsMenu).vm.$emit('action', 'download');
    await flushPromises();
    expect(wrapper.text()).toContain('The vocabulary list could not be loaded.');
    expect(wrapper.text()).toContain('boom');
  });

  it('sorts, filters and pages through the server API', async () => {
    mocks.listVocabularies.mockResolvedValue(page());
    const { wrapper } = await mountWithRouter(VocabularyListView, '/vocabularies');
    await flushPromises();
    await wrapper.get('#filter-name').setValue('Al');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(mocks.listVocabularies).toHaveBeenLastCalledWith(
      expect.objectContaining({ name: 'Al', page: 1, pageSize: 20 }),
    );
    await wrapper.get('#filter-status').setValue('ACTIVE');
    await flushPromises();
    expect(mocks.listVocabularies).toHaveBeenLastCalledWith(
      expect.objectContaining({ status: 'ACTIVE', page: 1 }),
    );
    const sortButton = wrapper.findAll('th button')[0];
    await sortButton.trigger('click');
    await flushPromises();
    expect(mocks.listVocabularies).toHaveBeenLastCalledWith(
      expect.objectContaining({ sort: '-name' }),
    );
  });
});
