import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import VocabularySearchView from '@/views/VocabularySearchView.vue';
import { searchVocabularies } from '@/api/endpoints';
import { resetAuth } from './authMock';
import { apiError, findButton, makeIssue, makeSearchItem, mountView, pageOf } from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  searchVocabularies: vi.fn(),
  downloadVocabularyContent: vi.fn(),
  downloadVocabularyVersionContent: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedSearch = vi.mocked(searchVocabularies);

describe('VocabularySearchView (D38)', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    mockedSearch.mockResolvedValue(
      pageOf([
        makeSearchItem({ name: 'Health', version: 2, latest: true }),
        makeSearchItem({
          name: 'Legacy',
          version: 1,
          status: 'DEPRECATED',
          latest: false,
          href: '/vocabularies/Legacy/versions/1',
        }),
      ]),
    );
  });

  it('searches by name and optional version and shows the results', async () => {
    const { wrapper } = await mountView(VocabularySearchView, { route: '/vocabularies/search' });
    await flushPromises();
    await wrapper.find('#search-name-0').setValue('Health');
    await findButton(wrapper, 'Add item').trigger('click');
    await wrapper.find('#search-name-1').setValue('Legacy');
    await wrapper.find('#search-version-1').setValue('1');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedSearch).toHaveBeenCalledWith([{ name: 'Health' }, { name: 'Legacy', version: 1 }]);
    const rows = wrapper.findAll('tbody tr');
    expect(rows).toHaveLength(2);
    expect(rows[0].text()).toContain('Health');
    expect(rows[0].text()).toContain('Yes');
    expect(rows[1].text()).toContain('Legacy');
    expect(rows[1].text()).toContain('Deprecated');
    expect(rows[1].text()).toContain('No');
    expect(wrapper.find('a[href="/vocabularies/Legacy/versions/1"]').exists()).toBe(true);
  });

  it('removes an item row', async () => {
    const { wrapper } = await mountView(VocabularySearchView, { route: '/vocabularies/search' });
    await flushPromises();
    await findButton(wrapper, 'Add item').trigger('click');
    expect(wrapper.find('#search-name-1').exists()).toBe(true);
    await wrapper.find('button[aria-label="Remove item 2"]').trigger('click');
    expect(wrapper.find('#search-name-1').exists()).toBe(false);
  });

  it('refuses an empty search', async () => {
    const { wrapper } = await mountView(VocabularySearchView, { route: '/vocabularies/search' });
    await flushPromises();
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedSearch).not.toHaveBeenCalled();
    expect(wrapper.find('[role="alert"]').text()).toContain('Enter at least one vocabulary name.');
  });

  it('shows No results found when nothing matches', async () => {
    mockedSearch.mockResolvedValue(pageOf([]));
    const { wrapper } = await mountView(VocabularySearchView, { route: '/vocabularies/search' });
    await flushPromises();
    await wrapper.find('#search-name-0').setValue('Missing');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('No results found.');
  });

  it('shows the problem detail and the issue details on an error', async () => {
    mockedSearch.mockRejectedValue(
      apiError(400, 'The input message is incorrect', [
        makeIssue({ detail: "Query parameter 'items' must not be empty.", location: undefined }),
      ]),
    );
    const { wrapper } = await mountView(VocabularySearchView, { route: '/vocabularies/search' });
    await flushPromises();
    await wrapper.find('#search-name-0').setValue('Health');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    const alert = wrapper.find('[role="alert"]');
    expect(alert.text()).toContain('The input message is incorrect');
    expect(alert.text()).toContain("Query parameter 'items' must not be empty.");
  });
});
