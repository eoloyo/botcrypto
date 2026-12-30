import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import VocabularyListView from '@/views/VocabularyListView.vue';
import { getVocabularies, updateVocabularyStatus } from '@/api/endpoints';
import { authState, resetAuth } from './authMock';
import { apiError, findButton, makeVocabulary, mountView, pageOf } from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  getVocabularies: vi.fn(),
  updateVocabularyStatus: vi.fn(),
  downloadVocabularyContent: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedGet = vi.mocked(getVocabularies);
const mockedPatch = vi.mocked(updateVocabularyStatus);

async function openRowMenu(
  wrapper: Awaited<ReturnType<typeof mountView>>['wrapper'],
  name: string,
) {
  const trigger = wrapper.find(`button[aria-label="Actions for ${name}"]`);
  expect(trigger.exists()).toBe(true);
  await trigger.trigger('click');
}

async function clickMenuItem(
  wrapper: Awaited<ReturnType<typeof mountView>>['wrapper'],
  label: string,
) {
  const item = wrapper.findAll('[role="menuitem"]').find((candidate) => candidate.text() === label);
  if (!item) throw new Error(`Menu item '${label}' not found`);
  await item.trigger('click');
}

describe('VocabularyListView', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    mockedGet.mockResolvedValue(pageOf([makeVocabulary()]));
    mockedPatch.mockResolvedValue(makeVocabulary({ status: 'DEPRECATED' }));
  });

  it('renders the decided columns and the row (D100, D159)', async () => {
    const { wrapper, router } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    const headers = wrapper.findAll('th').map((th) => th.text());
    expect(headers).toEqual([
      'Name',
      'Status',
      'Latest version',
      'Description',
      'Creator',
      'Date created',
      'Last updated',
      'Actions',
    ]);
    // The first vocabulary link on the page is a row link, not the search entry
    // point (the search entry is a button), so link-based flows reach a vocabulary.
    const firstLink = wrapper.find('a[href*="/vocabularies/"]');
    expect(firstLink.exists()).toBe(true);
    expect(firstLink.attributes('href')).toBe('/vocabularies/Health');
    await findButton(wrapper, 'Vocabulary search').trigger('click');
    await flushPromises();
    expect(router.currentRoute.value.path).toBe('/vocabularies/search');
    expect(wrapper.text()).toContain('Health');
    expect(wrapper.text()).toContain('Active');
    expect(wrapper.text()).toContain('2026-11-18 09:27 UTC');
    expect(wrapper.find('button[aria-label="Actions for Health"]').exists()).toBe(true);
  });

  it('loads with the default sort name ascending and page size 20 (D23, D34)', async () => {
    await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    expect(mockedGet).toHaveBeenCalledWith(
      expect.objectContaining({ sort: 'name', page: 1, pageSize: 20 }),
    );
  });

  it('shows the empty state without a page counter (D34, D177)', async () => {
    mockedGet.mockResolvedValue(pageOf([]));
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    expect(wrapper.text()).toContain('No vocabularies found.');
    expect(wrapper.text()).not.toContain('Page 1 of');
  });

  it('shows the load error text with the problem detail in one alert (D34, D114)', async () => {
    mockedGet.mockRejectedValue(apiError(500, 'Internal Server Error'));
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    const alerts = wrapper.findAll('[role="alert"]');
    expect(alerts).toHaveLength(1);
    expect(alerts[0].text()).toContain('The vocabulary list could not be loaded.');
    expect(alerts[0].text()).toContain('Internal Server Error');
  });

  it('shows the forbidden text on a 403 (D18)', async () => {
    mockedGet.mockRejectedValue(apiError(403, 'Forbidden'));
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toBe(
      'You are not authorized to perform this action.',
    );
  });

  it('shows the deprecation icon with the decided accessible name, not as row text (D36, D72)', async () => {
    mockedGet.mockResolvedValue(pageOf([makeVocabulary({ status: 'DEPRECATED' })]));
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    const icon = wrapper.find('[role="img"]');
    expect(icon.exists()).toBe(true);
    expect(icon.attributes('aria-label')).toBe(
      'This vocabulary is deprecated. Its use is discouraged.',
    );
    expect(icon.attributes('title')).toBe('This vocabulary is deprecated. Its use is discouraged.');
    const row = wrapper.find('tbody tr');
    expect(row.text()).not.toContain('Its use is discouraged');
  });

  it('pages with Previous page, Next page and Page <n> of <m> (D115)', async () => {
    mockedGet.mockImplementation((query) =>
      Promise.resolve(pageOf([makeVocabulary()], { page: query.page, totalPages: 2, total: 21 })),
    );
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    expect(wrapper.text()).toContain('Page 1 of 2');
    await findButton(wrapper, 'Next page').trigger('click');
    await flushPromises();
    expect(mockedGet).toHaveBeenLastCalledWith(expect.objectContaining({ page: 2 }));
    expect(wrapper.text()).toContain('Page 2 of 2');
    await findButton(wrapper, 'Previous page').trigger('click');
    await flushPromises();
    expect(mockedGet).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 }));
  });

  it('sorts ascending on a new column and reverses the active column (D50, D163)', async () => {
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    const nameHeader = wrapper.find('th[aria-sort="ascending"]');
    expect(nameHeader.text()).toContain('Name');

    // D50: a click on the active sort column (Name ascending) reverses it.
    await nameHeader.find('button').trigger('click');
    await flushPromises();
    expect(mockedGet).toHaveBeenLastCalledWith(expect.objectContaining({ sort: '-name' }));
    expect(wrapper.find('th[aria-sort="descending"]').text()).toContain('Name');

    // A click on a column that is not the active sort sorts it ascending.
    const statusHeader = wrapper
      .findAll('th')
      .find((th) => th.text().includes('Status') && th.find('button').exists());
    await statusHeader?.find('button').trigger('click');
    await flushPromises();
    expect(mockedGet).toHaveBeenLastCalledWith(expect.objectContaining({ sort: 'status' }));
  });

  it('sends the typed name filter as is and the status filter (D19, D72)', async () => {
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    const nameInput = wrapper.find('#filter-name');
    await nameInput.setValue('Heal');
    await nameInput.trigger('change');
    await flushPromises();
    expect(mockedGet).toHaveBeenLastCalledWith(expect.objectContaining({ name: 'Heal', page: 1 }));

    const statusSelect = wrapper.find('#filter-status');
    await statusSelect.setValue('ACTIVE');
    await flushPromises();
    expect(mockedGet).toHaveBeenLastCalledWith(
      expect.objectContaining({ status: 'ACTIVE', page: 1 }),
    );
  });

  it('hides the write actions from a viewer (D18)', async () => {
    resetAuth(['GA_VOCABULARY_VIEWER']);
    authState.userName = 'ga-viewer';
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    expect(wrapper.text()).not.toContain('New Vocabulary +');
    await openRowMenu(wrapper, 'Health');
    const labels = wrapper.findAll('[role="menuitem"]').map((item) => item.text());
    expect(labels).toContain('View vocabulary details');
    expect(labels).toContain('History');
    expect(labels).toContain('Download vocabulary');
    expect(labels).not.toContain('Update');
    expect(labels).not.toContain('Deprecate');
  });

  it('shows New Vocabulary + and the write actions to an admin (D18, D72)', async () => {
    const { wrapper, router } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    await findButton(wrapper, 'New Vocabulary +').trigger('click');
    await flushPromises();
    expect(router.currentRoute.value.path).toBe('/vocabularies/new');
    await openRowMenu(wrapper, 'Health');
    const labels = wrapper.findAll('[role="menuitem"]').map((item) => item.text());
    expect(labels).toContain('Update');
    expect(labels).toContain('Deprecate');
  });

  it('asks for confirmation before a status change and shows the success message (D60, D209)', async () => {
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    await openRowMenu(wrapper, 'Health');
    await clickMenuItem(wrapper, 'Deprecate');
    const dialog = wrapper.find('[role="dialog"]');
    expect(dialog.exists()).toBe(true);
    expect(dialog.text()).toContain('Update vocabulary status');
    expect(dialog.text()).toContain("Do you want to deprecate 'Health'?");
    await findButton(wrapper, 'Confirm').trigger('click');
    await flushPromises();
    expect(mockedPatch).toHaveBeenCalledWith('Health', 'DEPRECATED');
    const status = wrapper.find('[role="status"]');
    expect(status.text()).toBe('Status of Health changed to Deprecated.');
  });

  it('sends no request when the dialog is cancelled (D209)', async () => {
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    await openRowMenu(wrapper, 'Health');
    await clickMenuItem(wrapper, 'Deprecate');
    await findButton(wrapper, 'Cancel').trigger('click');
    await flushPromises();
    expect(mockedPatch).not.toHaveBeenCalled();
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false);
  });

  it('offers Activate on a DEPRECATED vocabulary (D60)', async () => {
    mockedGet.mockResolvedValue(pageOf([makeVocabulary({ status: 'DEPRECATED' })]));
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();
    await openRowMenu(wrapper, 'Health');
    await clickMenuItem(wrapper, 'Activate');
    expect(wrapper.find('[role="dialog"]').text()).toContain("Do you want to activate 'Health'?");
    await findButton(wrapper, 'Confirm').trigger('click');
    await flushPromises();
    expect(mockedPatch).toHaveBeenCalledWith('Health', 'ACTIVE');
  });

  it('shows the decided texts when the status change fails (D72)', async () => {
    const { wrapper } = await mountView(VocabularyListView, { route: '/vocabularies' });
    await flushPromises();

    mockedPatch.mockRejectedValue(apiError(404, "Vocabulary with name 'Health' was not found."));
    await openRowMenu(wrapper, 'Health');
    await clickMenuItem(wrapper, 'Deprecate');
    await findButton(wrapper, 'Confirm').trigger('click');
    await flushPromises();
    let alert = wrapper.find('[role="alert"]');
    expect(alert.text()).toContain('Vocabulary not found. The status was not changed.');
    expect(alert.text()).toContain("Vocabulary with name 'Health' was not found.");

    mockedPatch.mockRejectedValue(apiError(500, 'boom'));
    await openRowMenu(wrapper, 'Health');
    await clickMenuItem(wrapper, 'Deprecate');
    await findButton(wrapper, 'Confirm').trigger('click');
    await flushPromises();
    alert = wrapper.find('[role="alert"]');
    expect(alert.text()).toContain('The vocabulary status could not be updated.');
    expect(alert.text()).toContain('Something went wrong. Retry later or contact support.');
    expect(alert.text()).toContain('boom');
  });
});
