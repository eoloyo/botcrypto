import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import ExternalVocabularySearchView from '@/views/ExternalVocabularySearchView.vue';
import { searchExternalVocabularies } from '@/api/endpoints';
import { resetAuth } from './authMock';
import { apiError, makeExternal, mountView, pageOf } from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  searchExternalVocabularies: vi.fn(),
  downloadExternalVocabularyContent: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedSearch = vi.mocked(searchExternalVocabularies);

describe('ExternalVocabularySearchView (D38)', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    mockedSearch.mockResolvedValue(pageOf([makeExternal()]));
  });

  it('searches by a single namespace URI', async () => {
    const { wrapper } = await mountView(ExternalVocabularySearchView, {
      route: '/external-vocabularies/search',
    });
    await flushPromises();
    await wrapper.find('#search-single').setValue('http://purl.org/dc/terms');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedSearch).toHaveBeenCalledWith({ namespaceUri: 'http://purl.org/dc/terms' });
    expect(wrapper.findAll('tbody tr')).toHaveLength(1);
    expect(wrapper.text()).toContain('DublinCore');
  });

  it('searches by a single alias URI', async () => {
    const { wrapper } = await mountView(ExternalVocabularySearchView, {
      route: '/external-vocabularies/search',
    });
    await flushPromises();
    await wrapper.find('#search-mode').setValue('aliasUri');
    await wrapper.find('#search-single').setValue('https://purl.org/dc/terms');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedSearch).toHaveBeenCalledWith({ aliasUri: 'https://purl.org/dc/terms' });
  });

  it('searches with batch namespace and alias URIs, one per line', async () => {
    const { wrapper } = await mountView(ExternalVocabularySearchView, {
      route: '/external-vocabularies/search',
    });
    await flushPromises();
    await wrapper.find('#search-mode').setValue('both');
    await wrapper
      .find('#search-namespaces')
      .setValue('http://purl.org/dc/terms\nhttps://schema.org\n');
    await wrapper.find('#search-aliases').setValue('https://purl.org/dc/terms\n');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedSearch).toHaveBeenCalledWith({
      namespaceUris: ['http://purl.org/dc/terms', 'https://schema.org'],
      aliasUris: ['https://purl.org/dc/terms'],
    });
  });

  it('refuses an empty criterion', async () => {
    const { wrapper } = await mountView(ExternalVocabularySearchView, {
      route: '/external-vocabularies/search',
    });
    await flushPromises();
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedSearch).not.toHaveBeenCalled();
    expect(wrapper.find('[role="alert"]').text()).toContain('Namespace URI is required.');
  });

  it('shows No results found when nothing matches', async () => {
    mockedSearch.mockResolvedValue(pageOf([]));
    const { wrapper } = await mountView(ExternalVocabularySearchView, {
      route: '/external-vocabularies/search',
    });
    await flushPromises();
    await wrapper.find('#search-single').setValue('http://unknown.example/');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('No results found.');
  });

  it('shows the problem detail on an error', async () => {
    mockedSearch.mockRejectedValue(apiError(400, 'The input message is incorrect'));
    const { wrapper } = await mountView(ExternalVocabularySearchView, {
      route: '/external-vocabularies/search',
    });
    await flushPromises();
    await wrapper.find('#search-single').setValue('http://purl.org/dc/terms');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toContain('The input message is incorrect');
  });
});
