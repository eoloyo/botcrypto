import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mountWithRouter } from './helpers';

const mocks = vi.hoisted(() => ({
  getVocabulary: vi.fn(),
  listVersions: vi.fn(),
  getVersion: vi.fn(),
  downloadVocabularyContent: vi.fn(),
  patchVocabularyStatus: vi.fn(),
  saveBlob: vi.fn(),
  isAdmin: vi.fn(() => true),
}));

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>();
  return {
    ...actual,
    getVocabulary: mocks.getVocabulary,
    listVersions: mocks.listVersions,
    getVersion: mocks.getVersion,
    downloadVocabularyContent: mocks.downloadVocabularyContent,
    patchVocabularyStatus: mocks.patchVocabularyStatus,
    saveBlob: mocks.saveBlob,
  };
});

vi.mock('../src/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth')>();
  return { ...actual, isAdmin: () => mocks.isAdmin() };
});

import VocabularyDetailsView from '../src/views/VocabularyDetailsView.vue';
import ConfirmDialog from '../src/components/ConfirmDialog.vue';
import ActionsMenu from '../src/components/ActionsMenu.vue';
import { ApiError } from '../src/api';
import { clearFlash, flash } from '../src/flash';

const vocab = {
  href: '/v1/vocabularies/Alpha',
  contentHref: '/v1/content/Alpha',
  name: 'Alpha',
  version: 2,
  description: 'Latest version description',
  status: 'ACTIVE' as const,
  createdBy: 'admin@example.org',
  creationDate: '2026-11-20T10:15:00Z',
  lastUpdateDate: '2026-11-21T11:30:00Z',
};

const v1 = {
  href: '/v1/vocabularies/Alpha/versions/1',
  contentHref: '/v1/content/Alpha/versions/1',
  latestVersionHref: '/v1/vocabularies/Alpha/versions/1',
  name: 'Alpha',
  version: 1,
  description: 'First description',
  changelog: 'Initial version.',
  status: 'DEPRECATED' as const,
  createdBy: 'admin@example.org',
  creationDate: '2026-11-20T10:15:00Z',
  lastUpdateDate: '2026-11-20T10:15:00Z',
};

const v2 = {
  ...v1,
  href: '/v1/vocabularies/Alpha/versions/2',
  contentHref: '/v1/content/Alpha/versions/2',
  latestVersionHref: '/v1/vocabularies/Alpha/versions/2',
  version: 2,
  description: 'Second description',
  changelog: 'Changed description',
  status: 'ACTIVE' as const,
  creationDate: '2026-11-21T11:30:00Z',
  lastUpdateDate: '2026-11-21T11:30:00Z',
};

function versionsPage(items: unknown[], page = 1, totalPages = 1) {
  return { page, totalPages, total: items.length, pageSize: 100, items };
}

describe('VocabularyDetailsView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.isAdmin.mockReturnValue(true);
    mocks.getVocabulary.mockResolvedValue(vocab);
    mocks.listVersions.mockResolvedValue(versionsPage([v2, v1]));
    clearFlash();
  });

  it('renders header, versions and the selected version panel', async () => {
    const { wrapper } = await mountWithRouter(
      VocabularyDetailsView,
      '/vocabularies/Alpha/versions/2',
    );
    await flushPromises();
    expect(wrapper.text()).toContain('Back to vocabulary list');
    expect(wrapper.text()).toContain('Alpha');
    expect(wrapper.text()).toContain('Latest version description');
    expect(wrapper.text()).toContain('Version 2');
    expect(wrapper.text()).toContain('Changed description');
    expect(wrapper.text()).toContain('admin@example.org');
    expect(wrapper.text()).toContain('This version is deprecated.');
    expect(wrapper.text()).toContain('Latest ACTIVE version: 2');
    expect(wrapper.text()).toContain('Download');
  });

  it('shows the D35 not found message on 404', async () => {
    mocks.getVocabulary.mockRejectedValue(
      new ApiError(404, { type: 'urn:problem-type:belgif:resourceNotFound' }),
    );
    const { wrapper } = await mountWithRouter(VocabularyDetailsView, '/vocabularies/Missing');
    await flushPromises();
    expect(wrapper.text()).toContain('Vocabulary not found.');
    expect(wrapper.text()).toContain('Back to vocabulary list');
  });

  it('shows the versions error text and detail for other failures', async () => {
    mocks.listVersions.mockRejectedValue(
      new ApiError(503, {
        type: 'urn:problem-type:belgif:serviceUnavailable',
        detail: 'The vocabulary store is not available.',
      }),
    );
    const { wrapper } = await mountWithRouter(VocabularyDetailsView, '/vocabularies/Alpha');
    await flushPromises();
    expect(wrapper.text()).toContain('The version history could not be loaded.');
    expect(wrapper.text()).toContain('The vocabulary store is not available.');
  });

  it('loads all version pages with pageSize 100', async () => {
    mocks.listVersions
      .mockResolvedValueOnce(versionsPage([v2], 1, 2))
      .mockResolvedValueOnce(versionsPage([v1], 2, 2));
    const { wrapper } = await mountWithRouter(VocabularyDetailsView, '/vocabularies/Alpha');
    await flushPromises();
    expect(mocks.listVersions).toHaveBeenCalledTimes(2);
    expect(mocks.listVersions).toHaveBeenNthCalledWith(1, 'Alpha', { page: 1, pageSize: 100 });
    expect(mocks.listVersions).toHaveBeenNthCalledWith(2, 'Alpha', { page: 2, pageSize: 100 });
    expect(wrapper.text()).toContain('First description');
  });

  it('fetches a selected version that is not in the list and shows version errors', async () => {
    mocks.listVersions.mockResolvedValue(versionsPage([v1]));
    mocks.getVersion.mockResolvedValue(v2);
    const { wrapper } = await mountWithRouter(
      VocabularyDetailsView,
      '/vocabularies/Alpha/versions/2',
    );
    await flushPromises();
    expect(mocks.getVersion).toHaveBeenCalledWith('Alpha', 2);
    expect(wrapper.text()).toContain('Version 2');

    mocks.getVersion.mockRejectedValue(
      new ApiError(404, {
        type: 'urn:problem-type:belgif:resourceNotFound',
        detail: 'Version 9 of vocabulary Alpha was not found.',
      }),
    );
    const second = await mountWithRouter(VocabularyDetailsView, '/vocabularies/Alpha/versions/9');
    await flushPromises();
    expect(second.wrapper.text()).toContain('Version 9 of vocabulary Alpha was not found.');
  });

  it('shows the vocabulary deprecation banner and no active recommendation when none exists', async () => {
    mocks.getVocabulary.mockResolvedValue({ ...vocab, status: 'DEPRECATED' });
    mocks.listVersions.mockResolvedValue(versionsPage([{ ...v1, status: 'DEPRECATED' }]));
    const { wrapper } = await mountWithRouter(VocabularyDetailsView, '/vocabularies/Alpha');
    await flushPromises();
    expect(wrapper.text()).toContain('This vocabulary is deprecated. Its use is discouraged.');
    expect(wrapper.text()).not.toContain('Latest ACTIVE version:');
  });

  it('downloads a version and shows a download error', async () => {
    mocks.downloadVocabularyContent.mockResolvedValue(new Blob(['x']));
    const { wrapper } = await mountWithRouter(
      VocabularyDetailsView,
      '/vocabularies/Alpha/versions/2',
    );
    await flushPromises();
    const downloadButtons = wrapper.findAll('button').filter((b) => b.text() === 'Download');
    await downloadButtons[downloadButtons.length - 1].trigger('click');
    await flushPromises();
    expect(mocks.downloadVocabularyContent).toHaveBeenCalledWith('Alpha', 2);
    expect(mocks.saveBlob).toHaveBeenCalledWith(expect.any(Blob), 'Alpha-v2.ttl');

    mocks.downloadVocabularyContent.mockRejectedValue(
      new ApiError(503, { type: 'urn:problem-type:belgif:serviceUnavailable', detail: 'down' }),
    );
    await wrapper.findComponent(ActionsMenu).vm.$emit('action', 'download');
    await flushPromises();
    expect(wrapper.text()).toContain('The version history could not be loaded.');
    expect(wrapper.text()).toContain('down');
  });

  it('confirms a status change and shows the D60 success message', async () => {
    mocks.patchVocabularyStatus.mockResolvedValue({ ...vocab, status: 'DEPRECATED' });
    const { wrapper } = await mountWithRouter(VocabularyDetailsView, '/vocabularies/Alpha');
    await flushPromises();
    const deprecate = wrapper.findAll('button').find((b) => b.text() === 'Deprecate');
    expect(deprecate).toBeDefined();
    await deprecate!.trigger('click');
    await flushPromises();
    const dialog = wrapper.findComponent(ConfirmDialog);
    expect(dialog.props('text')).toBe("Do you want to deprecate 'Alpha'?");
    dialog.vm.$emit('confirm');
    await flushPromises();
    expect(mocks.patchVocabularyStatus).toHaveBeenCalledWith('Alpha', 'DEPRECATED');
    expect(flash.success).toBe('Status of Alpha changed to Deprecated.');
  });

  it('hides admin actions for a viewer', async () => {
    mocks.isAdmin.mockReturnValue(false);
    const { wrapper } = await mountWithRouter(VocabularyDetailsView, '/vocabularies/Alpha');
    await flushPromises();
    expect(wrapper.findAll('button').some((b) => b.text() === 'Update')).toBe(false);
    expect(wrapper.findAll('button').some((b) => b.text() === 'Deprecate')).toBe(false);
  });
});
