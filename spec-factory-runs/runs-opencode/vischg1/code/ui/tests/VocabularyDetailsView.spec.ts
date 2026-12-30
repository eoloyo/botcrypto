import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import VocabularyDetailsView from '@/views/VocabularyDetailsView.vue';
import {
  getVocabulary,
  getVocabularyVersion,
  getVocabularyVersions,
  updateVocabularyStatus,
} from '@/api/endpoints';
import { flash, setFlash } from '@/stores/flash';
import { resetAuth } from './authMock';
import { apiError, findButton, makeVocabulary, makeVersion, mountView, pageOf } from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  getVocabulary: vi.fn(),
  getVocabularyVersions: vi.fn(),
  getVocabularyVersion: vi.fn(),
  updateVocabularyStatus: vi.fn(),
  downloadVocabularyVersionContent: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedGetVocabulary = vi.mocked(getVocabulary);
const mockedGetVersions = vi.mocked(getVocabularyVersions);
const mockedGetVersion = vi.mocked(getVocabularyVersion);
const mockedPatch = vi.mocked(updateVocabularyStatus);

describe('VocabularyDetailsView', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    flash.notice = null;
    flash.warnings = [];
    mockedGetVocabulary.mockResolvedValue(makeVocabulary());
    mockedGetVersions.mockResolvedValue(
      pageOf(
        [
          makeVersion({ version: 2, status: 'ACTIVE' }),
          makeVersion({ version: 1, status: 'DEPRECATED', changelog: 'Initial version.' }),
        ],
        { total: 2, totalPages: 1 },
      ),
    );
    mockedPatch.mockResolvedValue(makeVocabulary({ status: 'DEPRECATED' }));
  });

  it('shows the header and the version history newest first (D35)', async () => {
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    expect(wrapper.find('h1').text()).toBe('Health');
    expect(wrapper.text()).toContain('Active');
    expect(wrapper.text()).toContain('Vocabulary defining health resource types.');
    expect(wrapper.text()).toContain('Back to vocabulary list');
    const headers = wrapper.findAll('th').map((th) => th.text());
    expect(headers).toEqual([
      'Version',
      'Status',
      'Date created',
      'Description',
      'Change log',
      'Actions',
    ]);
    const rows = wrapper.findAll('tbody tr');
    expect(rows[0].text()).toContain('2');
    expect(rows[1].text()).toContain('1');
    expect(wrapper.find('button[aria-label="Actions for version 2"]').exists()).toBe(true);
  });

  it('loads the versions with pageSize 100 and fetches further pages (D35)', async () => {
    mockedGetVersions
      .mockResolvedValueOnce(
        pageOf([makeVersion({ version: 3 }), makeVersion({ version: 2 })], {
          page: 1,
          total: 3,
          totalPages: 2,
        }),
      )
      .mockResolvedValueOnce(
        pageOf([makeVersion({ version: 1 })], { page: 2, total: 3, totalPages: 2 }),
      );
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    expect(mockedGetVersions).toHaveBeenCalledTimes(2);
    expect(mockedGetVersions).toHaveBeenNthCalledWith(1, 'Health', 1, 100);
    expect(mockedGetVersions).toHaveBeenNthCalledWith(2, 'Health', 2, 100);
    expect(wrapper.findAll('tbody tr')).toHaveLength(3);
  });

  it('opens the version panel of the selected version with aria-current on the row (D35, D163)', async () => {
    const { wrapper } = await mountView(VocabularyDetailsView, {
      route: '/vocabularies/Health/versions/1',
    });
    await flushPromises();
    const panel = wrapper.find('section[aria-label="Version 1"]');
    expect(panel.exists()).toBe(true);
    expect(panel.text()).toContain('Initial version.');
    expect(panel.text()).toContain('ga-admin@example.com');
    expect(panel.text()).toContain('Download');
    const current = wrapper.find('tr[aria-current="true"]');
    expect(current.exists()).toBe(true);
    expect(current.text()).toContain('1');
  });

  it('fetches a single version when it is not in the loaded pages', async () => {
    mockedGetVersion.mockResolvedValue(makeVersion({ version: 7 }));
    const { wrapper } = await mountView(VocabularyDetailsView, {
      route: '/vocabularies/Health/versions/7',
    });
    await flushPromises();
    expect(mockedGetVersion).toHaveBeenCalledWith('Health', 7);
    expect(wrapper.find('section[aria-label="Version 7"]').exists()).toBe(true);
  });

  it('shows Vocabulary not found with a link back on a 404 or an invalid name (D35, D49)', async () => {
    mockedGetVocabulary.mockRejectedValue(
      apiError(404, "Vocabulary with name 'Health' was not found."),
    );
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toContain('Vocabulary not found.');
    expect(wrapper.text()).toContain('Back to vocabulary list');

    // An invalid path name (D37 pattern) is shown as not found without any
    // request: the API would rightly answer 400 (D49).
    mockedGetVocabulary.mockClear();
    const invalid = await mountView(VocabularyDetailsView, { route: '/vocabularies/lowercase' });
    await flushPromises();
    expect(invalid.wrapper.find('[role="alert"]').text()).toContain('Vocabulary not found.');
    expect(mockedGetVocabulary).not.toHaveBeenCalled();
  });

  it('shows the history load error with the problem detail on other errors (D35)', async () => {
    mockedGetVersions.mockRejectedValue(
      apiError(503, 'The vocabulary store is not available. Retry later.'),
    );
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    const alert = wrapper.find('[role="alert"]');
    expect(alert.text()).toContain('The version history could not be loaded.');
    expect(alert.text()).toContain('The vocabulary store is not available. Retry later.');
  });

  it('shows the deprecation banner with role status on a DEPRECATED vocabulary (D36, D115)', async () => {
    mockedGetVocabulary.mockResolvedValue(makeVocabulary({ status: 'DEPRECATED' }));
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    const banner = wrapper.find('[role="status"]');
    expect(banner.exists()).toBe(true);
    expect(banner.text()).toContain('This vocabulary is deprecated. Its use is discouraged.');
  });

  it('warns on an effectively deprecated version with the latest ACTIVE version link (D36, D118)', async () => {
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    const rows = wrapper.findAll('tbody tr');
    // Version 1 is DEPRECATED, the vocabulary is ACTIVE, version 2 is the latest ACTIVE.
    expect(rows[1].text()).toContain('This version is deprecated.');
    const link = rows[1].findAll('a').find((anchor) => anchor.text().includes('Latest ACTIVE'));
    expect(link?.text()).toBe('Latest ACTIVE version: 2');
    expect(link?.attributes('href')).toBe('/vocabularies/Health/versions/2');
    // Version 2 is ACTIVE: no warning.
    expect(rows[0].text()).not.toContain('This version is deprecated.');
  });

  it('shows no latest ACTIVE version link for a version of a DEPRECATED vocabulary (D64)', async () => {
    mockedGetVocabulary.mockResolvedValue(makeVocabulary({ status: 'DEPRECATED' }));
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    const rows = wrapper.findAll('tbody tr');
    // Version 2 is ACTIVE but the vocabulary is DEPRECATED: effectively deprecated.
    expect(rows[0].text()).toContain('This version is deprecated.');
    expect(rows[0].text()).not.toContain('Latest ACTIVE version');
  });

  it('shows the notification and the validation warnings after a creation (D14, D72, D109)', async () => {
    setFlash('Version 1 of Health was created.', [
      {
        code: 'externalReferenceSkipped',
        description: "Cannot resolve external namespace 'http://purl.org/dc/terms/'.",
        location: "prefix 'dcterms' -> 'http://purl.org/dc/terms/'",
      },
    ]);
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    const notice = wrapper.find('[role="status"]');
    expect(notice.text()).toBe('Version 1 of Health was created.');
    const warnings = wrapper.find('section[aria-label="Validation warnings"]');
    expect(warnings.exists()).toBe(true);
    expect(warnings.find('[role="status"]').text()).toBe('1 warning found');
    expect(warnings.text()).toContain(
      "Cannot resolve external namespace 'http://purl.org/dc/terms/'.",
    );
    expect(warnings.text()).toContain("prefix 'dcterms' -> 'http://purl.org/dc/terms/'");
    // The flash is consumed once.
    expect(flash.notice).toBeNull();
  });

  it('changes the status after confirmation and shows the success message (D60, D209)', async () => {
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    await findButton(wrapper, 'Deprecate').trigger('click');
    const dialog = wrapper.find('[role="dialog"]');
    expect(dialog.text()).toContain("Do you want to deprecate 'Health'?");
    await findButton(wrapper, 'Confirm').trigger('click');
    await flushPromises();
    expect(mockedPatch).toHaveBeenCalledWith('Health', 'DEPRECATED');
    expect(wrapper.text()).toContain('Status of Health changed to Deprecated.');
    // The banner of the now DEPRECATED vocabulary appears.
    expect(wrapper.text()).toContain('This vocabulary is deprecated. Its use is discouraged.');
  });

  it('follows the version statuses after a status change of the vocabulary (D214)', async () => {
    // D214: deprecating the vocabulary deprecates its versions; the history is
    // reloaded so every place that shows a version's status shows the new one.
    mockedGetVersions
      .mockResolvedValueOnce(
        pageOf(
          [
            makeVersion({ version: 2, status: 'ACTIVE' }),
            makeVersion({ version: 1, status: 'ACTIVE' }),
          ],
          { total: 2, totalPages: 1 },
        ),
      )
      .mockResolvedValueOnce(
        pageOf(
          [
            makeVersion({ version: 2, status: 'DEPRECATED' }),
            makeVersion({ version: 1, status: 'DEPRECATED' }),
          ],
          { total: 2, totalPages: 1 },
        ),
      );
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    expect(wrapper.findAll('tbody tr')[0].text()).toContain('Active');
    await findButton(wrapper, 'Deprecate').trigger('click');
    await findButton(wrapper, 'Confirm').trigger('click');
    await flushPromises();
    expect(mockedPatch).toHaveBeenCalledWith('Health', 'DEPRECATED');
    expect(mockedGetVersions).toHaveBeenCalledTimes(2);
    const rows = wrapper.findAll('tbody tr');
    expect(rows[0].text()).toContain('Deprecated');
    expect(rows[1].text()).toContain('Deprecated');
  });

  it('hides the write actions from a viewer (D18)', async () => {
    resetAuth(['GA_VOCABULARY_VIEWER']);
    const { wrapper } = await mountView(VocabularyDetailsView, { route: '/vocabularies/Health' });
    await flushPromises();
    const buttonLabels = wrapper.findAll('button').map((button) => button.text());
    expect(buttonLabels).not.toContain('Deprecate');
    expect(buttonLabels).not.toContain('Activate');
    expect(buttonLabels).not.toContain('Update');
  });
});
