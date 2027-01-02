import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import VocabularyVersionCreateView from '@/views/VocabularyVersionCreateView.vue';
import { createVocabularyVersion, getVocabulary, getVocabularyContentText } from '@/api/endpoints';
import { flash } from '@/stores/flash';
import { resetAuth } from './authMock';
import {
  VALID_TURTLE,
  apiError,
  chooseFile,
  makeCreated,
  makeVocabulary,
  mountView,
} from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  getVocabulary: vi.fn(),
  getVocabularyContentText: vi.fn(),
  createVocabularyVersion: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedGetVocabulary = vi.mocked(getVocabulary);
const mockedGetContent = vi.mocked(getVocabularyContentText);
const mockedCreate = vi.mocked(createVocabularyVersion);

describe('VocabularyVersionCreateView', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    flash.notice = null;
    flash.warnings = [];
    mockedGetVocabulary.mockResolvedValue(
      makeVocabulary({ name: 'Health', version: 2, description: 'Latest description.' }),
    );
    mockedGetContent.mockResolvedValue(VALID_TURTLE);
    mockedCreate.mockResolvedValue(makeCreated({ name: 'Health', version: 3 }));
  });

  it('shows the forbidden message to a viewer (D18)', async () => {
    resetAuth(['GA_VOCABULARY_VIEWER']);
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toBe(
      'You are not authorized to perform this action.',
    );
    expect(wrapper.find('form').exists()).toBe(false);
  });

  it('pre-fills the description, shows the current content and the fixed line (D33, D46)', async () => {
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    expect((wrapper.find('#description').element as HTMLTextAreaElement).value).toBe(
      'Latest description.',
    );
    expect(wrapper.text()).toContain('Health.ttl (current content)');
    expect(wrapper.text()).toContain(
      'Submitting creates version 3 and deprecates every older ACTIVE version.',
    );
    expect((wrapper.find('#changelog').element as HTMLInputElement).value).toBe('');
  });

  it('shows Vocabulary not found when the vocabulary does not exist or the name is invalid (D49)', async () => {
    mockedGetVocabulary.mockRejectedValue(
      apiError(404, "Vocabulary with name 'Health' was not found."),
    );
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toContain('Vocabulary not found.');

    // An invalid path name is shown as not found without any request (D49).
    mockedGetVocabulary.mockClear();
    const invalid = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/lowercase/versions/new',
    });
    await flushPromises();
    expect(invalid.wrapper.find('[role="alert"]').text()).toContain('Vocabulary not found.');
    expect(mockedGetVocabulary).not.toHaveBeenCalled();
  });

  it('requires the change log on Submit and sends nothing (D33, D101)', async () => {
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('Change log is required.');
    expect(mockedCreate).not.toHaveBeenCalled();
  });

  it('warns before anything is submitted when the vocabulary is DEPRECATED (D213)', async () => {
    mockedGetVocabulary.mockResolvedValue(
      makeVocabulary({ name: 'Health', version: 2, status: 'DEPRECATED' }),
    );
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    expect(wrapper.find('[role="status"]').text()).toBe(
      'This vocabulary is deprecated. Submitting makes it active again.',
    );
    expect(mockedCreate).not.toHaveBeenCalled();
  });

  it('does not show the deprecation warning for an ACTIVE vocabulary (D213)', async () => {
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    expect(wrapper.text()).not.toContain('This vocabulary is deprecated.');
  });

  it('shows a deprecated reference as a validation error and keeps the form open (D212, D14)', async () => {
    mockedCreate.mockRejectedValue(
      apiError(400, 'The uploaded content has validation errors.', [
        {
          type: 'urn:problem-type:belgif:input-validation:invalidInput',
          detail:
            "Referenced internal vocabulary 'Legacy' version 1 is deprecated. Use version 2, the latest ACTIVE version.",
          in: 'body',
          name: 'vocabularyFile',
          location:
            "prefix 'legacy' -> 'https://authority.example/vocabulary-manager/content/Legacy/versions/1#'",
        },
      ]),
    );
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    await wrapper.find('#changelog').setValue('References legacy.');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    const report = wrapper.find('section[aria-label="Validation report"]');
    expect(report.exists()).toBe(true);
    expect(report.find('[role="alert"]').text()).toBe('1 error found');
    expect(report.text()).toContain(
      "Referenced internal vocabulary 'Legacy' version 1 is deprecated. Use version 2, the latest ACTIVE version.",
    );
    expect(report.text()).toContain("prefix 'legacy' -> '");
    expect(wrapper.find('#changelog').exists()).toBe(true);
  });

  it('sends the current content fetched from the API when no new file is chosen (D33)', async () => {
    const { wrapper, router } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    await wrapper.find('#changelog').setValue('Added new concepts.');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedGetContent).toHaveBeenCalledWith('Health');
    expect(mockedCreate).toHaveBeenCalledTimes(1);
    const [name, formData] = mockedCreate.mock.calls[0] as [string, FormData];
    expect(name).toBe('Health');
    expect(formData.get('description')).toBe('Latest description.');
    expect(formData.get('changelog')).toBe('Added new concepts.');
    const file = formData.get('vocabularyFile') as File;
    expect(file.name).toBe('Health.ttl');
    // D180: the details page opens with the new version selected.
    expect(router.currentRoute.value.path).toBe('/vocabularies/Health/versions/3');
    expect(flash.notice).toBe('Version 3 of Health was created.');
  });

  it('sends the replacement file when one is chosen (D33)', async () => {
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    await wrapper.find('#changelog').setValue('Replaced content.');
    await chooseFile(wrapper, '#vocabularyFile', new File([VALID_TURTLE], 'new.ttl'));
    await flushPromises();
    expect(wrapper.text()).toContain('Syntax check passed.');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    // D33 + D13: the current content was fetched once at mount for the browser
    // syntax check; choosing a file must not trigger further content fetches.
    expect(mockedGetContent).toHaveBeenCalledTimes(1);
    const formData = mockedCreate.mock.calls[0][1] as FormData;
    expect((formData.get('vocabularyFile') as File).name).toBe('new.ttl');
  });

  it('disables Submit while the replacement file is refused (D62, D76)', async () => {
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    await chooseFile(wrapper, '#vocabularyFile', new File([new Uint8Array(5242881)], 'big.ttl'));
    await flushPromises();
    expect(wrapper.text()).toContain('The file is larger than 5 MB.');
    const submit = wrapper.findAll('button').find((button) => button.text() === 'Submit');
    expect(submit?.attributes('disabled')).toBeDefined();
  });

  it('shows the problem detail on a 409 and keeps the form open (D46, D161)', async () => {
    mockedCreate.mockRejectedValue(
      apiError(409, "Version 3 of vocabulary 'Health' already has this content and description."),
    );
    const { wrapper } = await mountView(VocabularyVersionCreateView, {
      route: '/vocabularies/Health/versions/new',
    });
    await flushPromises();
    await wrapper.find('#changelog').setValue('Added new concepts.');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toContain(
      "Version 3 of vocabulary 'Health' already has this content and description.",
    );
    expect((wrapper.find('#changelog').element as HTMLInputElement).value).toBe(
      'Added new concepts.',
    );
  });
});
