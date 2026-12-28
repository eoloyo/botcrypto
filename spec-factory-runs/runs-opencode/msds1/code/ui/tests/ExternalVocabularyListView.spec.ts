import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mountWithRouter } from './helpers';

const mocks = vi.hoisted(() => ({
  listExternalVocabularies: vi.fn(),
  deleteExternalVocabulary: vi.fn(),
  downloadExternalVocabularyContent: vi.fn(),
  saveBlob: vi.fn(),
  isAdmin: vi.fn(() => true),
}));

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>();
  return {
    ...actual,
    listExternalVocabularies: mocks.listExternalVocabularies,
    deleteExternalVocabulary: mocks.deleteExternalVocabulary,
    downloadExternalVocabularyContent: mocks.downloadExternalVocabularyContent,
    saveBlob: mocks.saveBlob,
  };
});

vi.mock('../src/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth')>();
  return { ...actual, isAdmin: () => mocks.isAdmin() };
});

import ExternalVocabularyListView from '../src/views/ExternalVocabularyListView.vue';
import ConfirmDialog from '../src/components/ConfirmDialog.vue';
import { ApiError } from '../src/api';
import { clearFlash, flash } from '../src/flash';

const external = {
  href: '/v1/external-vocabularies/Ext One',
  name: 'Ext One',
  namespaceUri: 'https://example.org/ext#',
  aliasUris: ['https://example.org/alias#'],
  description: 'External copy',
  createdBy: 'admin@example.org',
  creationDate: '2026-11-20T10:15:00Z',
};

function page(items = [external], total = items.length, totalPages = 1) {
  return { page: 1, totalPages, total, pageSize: 20, items };
}

describe('ExternalVocabularyListView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.isAdmin.mockReturnValue(true);
    mocks.listExternalVocabularies.mockResolvedValue(page());
    clearFlash();
  });

  it('renders the D210 columns and admin actions', async () => {
    const { wrapper } = await mountWithRouter(ExternalVocabularyListView, '/external-vocabularies');
    await flushPromises();
    expect(wrapper.text()).toContain('External vocabularies');
    expect(wrapper.text()).toContain('Namespace URI');
    expect(wrapper.text()).toContain('Alias URIs');
    expect(wrapper.text()).toContain('Ext One');
    expect(wrapper.text()).toContain('https://example.org/ext#');
    expect(wrapper.text()).toContain('https://example.org/alias#');
    expect(wrapper.text()).toContain('2026-11-20 10:15 UTC');
    expect(wrapper.text()).toContain('Register external vocabulary +');
    expect(wrapper.text()).toContain('Remove');
  });

  it('hides register and remove from a viewer but keeps Download', async () => {
    mocks.isAdmin.mockReturnValue(false);
    const { wrapper } = await mountWithRouter(ExternalVocabularyListView, '/external-vocabularies');
    await flushPromises();
    expect(wrapper.text()).not.toContain('Register external vocabulary +');
    expect(wrapper.text()).not.toContain('Remove');
    expect(wrapper.text()).toContain('Download');
  });

  it('shows the empty state', async () => {
    mocks.listExternalVocabularies.mockResolvedValue(page([], 0, 0));
    const { wrapper } = await mountWithRouter(ExternalVocabularyListView, '/external-vocabularies');
    await flushPromises();
    expect(wrapper.text()).toContain('No external vocabularies found.');
  });

  it('shows the external list error text and detail', async () => {
    mocks.listExternalVocabularies.mockRejectedValue(
      new ApiError(503, {
        type: 'urn:problem-type:belgif:serviceUnavailable',
        detail: 'The vocabulary store is not available.',
      }),
    );
    const { wrapper } = await mountWithRouter(ExternalVocabularyListView, '/external-vocabularies');
    await flushPromises();
    expect(wrapper.text()).toContain('The external vocabulary list could not be loaded.');
    expect(wrapper.text()).toContain('The vocabulary store is not available.');
  });

  it('confirms removal with the D209 text, deletes and flashes the success message', async () => {
    mocks.deleteExternalVocabulary.mockResolvedValue(undefined);
    const { wrapper } = await mountWithRouter(ExternalVocabularyListView, '/external-vocabularies');
    await flushPromises();
    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'Remove')!
      .trigger('click');
    await flushPromises();
    const dialog = wrapper.findComponent(ConfirmDialog);
    expect(dialog.props('title')).toBe('Remove external vocabulary');
    expect(dialog.props('text')).toBe("Do you want to remove 'Ext One'?");
    dialog.vm.$emit('confirm');
    await flushPromises();
    expect(mocks.deleteExternalVocabulary).toHaveBeenCalledWith('Ext One');
    expect(flash.success).toBe('External vocabulary Ext One was removed.');
    expect(wrapper.text()).toContain('External vocabulary Ext One was removed.');
  });

  it('downloads content and reports download errors', async () => {
    mocks.downloadExternalVocabularyContent.mockResolvedValue(new Blob(['x']));
    const { wrapper } = await mountWithRouter(ExternalVocabularyListView, '/external-vocabularies');
    await flushPromises();
    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'Download')!
      .trigger('click');
    await flushPromises();
    expect(mocks.downloadExternalVocabularyContent).toHaveBeenCalledWith('Ext One');
    expect(mocks.saveBlob).toHaveBeenCalledWith(expect.any(Blob), 'Ext One.ttl');

    mocks.downloadExternalVocabularyContent.mockRejectedValue(
      new ApiError(500, { type: 'urn:problem-type:belgif:internalServerError', detail: 'broken' }),
    );
    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'Download')!
      .trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('Something went wrong. Retry later or contact support.');
    expect(wrapper.text()).toContain('broken');
  });
});
