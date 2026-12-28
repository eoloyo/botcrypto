import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import ExternalVocabularyListView from '@/views/ExternalVocabularyListView.vue';
import { deleteExternalVocabulary, getExternalVocabularies } from '@/api/endpoints';
import { flash, setFlash } from '@/stores/flash';
import { resetAuth } from './authMock';
import { apiError, findButton, makeExternal, mountView, pageOf } from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  getExternalVocabularies: vi.fn(),
  deleteExternalVocabulary: vi.fn(),
  downloadExternalVocabularyContent: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedGet = vi.mocked(getExternalVocabularies);
const mockedDelete = vi.mocked(deleteExternalVocabulary);

// D210: the row carries direct 'Download' and 'Remove' buttons, not a menu.
function rowButton(
  wrapper: Awaited<ReturnType<typeof mountView>>['wrapper'],
  name: string,
  label: string,
) {
  const row = wrapper.findAll('tr').find((candidate) => candidate.text().includes(name));
  if (!row) throw new Error(`Row '${name}' not found`);
  const button = row.findAll('button').find((candidate) => candidate.text() === label);
  if (!button) throw new Error(`Button '${label}' not found in row '${name}'`);
  return button;
}

describe('ExternalVocabularyListView (D210)', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    flash.notice = null;
    flash.warnings = [];
    mockedGet.mockResolvedValue(pageOf([makeExternal()]));
    mockedDelete.mockResolvedValue(undefined);
  });

  it('renders the decided columns (D210)', async () => {
    const { wrapper, router } = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    const headers = wrapper.findAll('th').map((th) => th.text());
    expect(headers).toEqual([
      'Name',
      'Namespace URI',
      'Alias URIs',
      'Description',
      'Created by',
      'Date created',
      'Actions',
    ]);
    expect(wrapper.text()).toContain('DublinCore');
    expect(wrapper.text()).toContain('http://purl.org/dc/terms');
    expect(wrapper.text()).toContain('https://purl.org/dc/terms');
    expect(mockedGet).toHaveBeenCalledWith(1, 20);
    // The search entry point is a button, not a link that looks like a
    // vocabulary detail link.
    expect(wrapper.find('a[href*="/external-vocabularies/search"]').exists()).toBe(false);
    await findButton(wrapper, 'External vocabulary search').trigger('click');
    await flushPromises();
    expect(router.currentRoute.value.path).toBe('/external-vocabularies/search');
  });

  it('shows the empty state', async () => {
    mockedGet.mockResolvedValue(pageOf([]));
    const { wrapper } = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    expect(wrapper.text()).toContain('No external vocabularies found.');
  });

  it('shows the load error with the problem detail', async () => {
    mockedGet.mockRejectedValue(apiError(500, 'boom'));
    const { wrapper } = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    const alert = wrapper.find('[role="alert"]');
    expect(alert.text()).toContain('The external vocabulary list could not be loaded.');
    expect(alert.text()).toContain('boom');
  });

  it('shows Register external vocabulary + to an admin and hides it from a viewer (D210, D18)', async () => {
    const adminView = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    expect(adminView.wrapper.text()).toContain('Register external vocabulary +');
    adminView.wrapper.unmount();

    resetAuth(['GA_VOCABULARY_VIEWER']);
    const viewerView = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    expect(viewerView.wrapper.text()).not.toContain('Register external vocabulary +');
    // D210, D18: a viewer sees 'Download' per row but no 'Remove'.
    expect(rowButton(viewerView.wrapper, 'DublinCore', 'Download').exists()).toBe(true);
    const removeButtons = viewerView.wrapper
      .findAll('tr')
      .find((candidate) => candidate.text().includes('DublinCore'))
      ?.findAll('button')
      .filter((button) => button.text() === 'Remove');
    expect(removeButtons ?? []).toHaveLength(0);
  });

  it('removes an external vocabulary after confirmation with the decided messages (D209, D210)', async () => {
    const { wrapper } = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    await rowButton(wrapper, 'DublinCore', 'Remove').trigger('click');
    const dialog = wrapper.find('[role="dialog"]');
    expect(dialog.text()).toContain("Do you want to remove 'DublinCore'?");
    await findButton(wrapper, 'Confirm').trigger('click');
    await flushPromises();
    expect(mockedDelete).toHaveBeenCalledWith('DublinCore');
    expect(wrapper.find('[role="status"]').text()).toBe(
      'External vocabulary DublinCore was removed.',
    );
  });

  it('sends no request when the remove dialog is cancelled (D209)', async () => {
    const { wrapper } = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    await rowButton(wrapper, 'DublinCore', 'Remove').trigger('click');
    await findButton(wrapper, 'Cancel').trigger('click');
    await flushPromises();
    expect(mockedDelete).not.toHaveBeenCalled();
  });

  it('shows the registration success message carried over the navigation (D210)', async () => {
    setFlash('External vocabulary DublinCore was registered.');
    const { wrapper } = await mountView(ExternalVocabularyListView, {
      route: '/external-vocabularies',
    });
    await flushPromises();
    expect(wrapper.find('[role="status"]').text()).toBe(
      'External vocabulary DublinCore was registered.',
    );
  });
});
