import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import VocabularyCreateView from '@/views/VocabularyCreateView.vue';
import { createVocabulary } from '@/api/endpoints';
import { flash } from '@/stores/flash';
import { resetAuth } from './authMock';
import {
  VALID_TURTLE,
  apiError,
  chooseFile,
  findButton,
  makeCreated,
  makeIssue,
  mountView,
} from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  createVocabulary: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedCreate = vi.mocked(createVocabulary);

async function fillValidForm(wrapper: Awaited<ReturnType<typeof mountView>>['wrapper']) {
  await wrapper.find('#name').setValue('Health');
  await wrapper.find('#description').setValue('Vocabulary defining health resource types.');
  await chooseFile(wrapper, '#vocabularyFile', new File([VALID_TURTLE], 'health.ttl'));
  await flushPromises();
}

describe('VocabularyCreateView', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    flash.notice = null;
    flash.warnings = [];
    mockedCreate.mockResolvedValue(makeCreated({ name: 'Health', version: 1 }));
  });

  it('shows the forbidden message to a user without the admin role (D18)', async () => {
    resetAuth(['GA_VOCABULARY_VIEWER']);
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toBe(
      'You are not authorized to perform this action.',
    );
    expect(wrapper.find('form').exists()).toBe(false);
  });

  it('labels the fields as decided and marks the required ones (D60, D141)', async () => {
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    const labels = wrapper.findAll('label').map((label) => label.text());
    expect(labels).toEqual(['Name *', 'Description *', 'Vocabulary file *']);
    expect(wrapper.find('#name').attributes('aria-required')).toBe('true');
    expect(wrapper.find('#description').attributes('aria-required')).toBe('true');
    expect(wrapper.find('#vocabularyFile').attributes('aria-required')).toBe('true');
    expect(wrapper.text()).toContain('Submit');
    expect(wrapper.text()).toContain('Cancel');
    // D32: no change log field on the creation form.
    expect(wrapper.find('#changelog').exists()).toBe(false);
  });

  it('checks every field on Submit, sends nothing and focuses the first error (D101)', async () => {
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedCreate).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('Name is required.');
    expect(wrapper.text()).toContain('Description is required.');
    expect(wrapper.text()).toContain('Vocabulary file is required.');
    expect(document.activeElement?.id).toBe('name');
  });

  it('shows the name pattern error under the field (D37)', async () => {
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    await wrapper.find('#name').setValue('health');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain(
      'Name must start with an upper-case letter and contain only letters and digits.',
    );
    expect(mockedCreate).not.toHaveBeenCalled();
  });

  it('refuses a file over 5 MB under Vocabulary file and disables Submit (D76, D62)', async () => {
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    const bigFile = new File([new Uint8Array(5242881)], 'big.ttl');
    await chooseFile(wrapper, '#vocabularyFile', bigFile);
    await flushPromises();
    expect(wrapper.text()).toContain('The file is larger than 5 MB.');
    const submit = findButton(wrapper, 'Submit');
    expect(submit.attributes('disabled')).toBeDefined();
  });

  it('shows the browser syntax error with the line and disables Submit (D13, D60, D62)', async () => {
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    const badFile = new File(
      ['@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .\nex:d ex:e .\n'],
      'bad.ttl',
    );
    await chooseFile(wrapper, '#vocabularyFile', badFile);
    await flushPromises();
    expect(wrapper.text()).toContain('Invalid Turtle syntax');
    expect(wrapper.text()).toContain('line 3');
    expect(findButton(wrapper, 'Submit').attributes('disabled')).toBeDefined();
  });

  it('shows Syntax check passed for a valid file and keeps Submit enabled (D13, D62)', async () => {
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    await chooseFile(wrapper, '#vocabularyFile', new File([VALID_TURTLE], 'health.ttl'));
    await flushPromises();
    expect(wrapper.text()).toContain('Syntax check passed.');
    expect(findButton(wrapper, 'Submit').attributes('disabled')).toBeUndefined();
  });

  it('creates the vocabulary with changelog Initial version and opens the details page (D32, D72)', async () => {
    const { wrapper, router } = await mountView(VocabularyCreateView, {
      route: '/vocabularies/new',
    });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedCreate).toHaveBeenCalledTimes(1);
    const formData = mockedCreate.mock.calls[0][0] as FormData;
    expect(formData.get('name')).toBe('Health');
    expect(formData.get('description')).toBe('Vocabulary defining health resource types.');
    expect(formData.get('changelog')).toBe('Initial version.');
    const file = formData.get('vocabularyFile') as File;
    expect(file.name).toBe('health.ttl');
    expect(router.currentRoute.value.path).toBe('/vocabularies/Health');
    expect(flash.notice).toBe('Version 1 of Health was created.');
  });

  it('shows the validation report above the form on a 400 and keeps the form open (D14, D90)', async () => {
    mockedCreate.mockRejectedValue(
      apiError(400, 'The input message is incorrect', [
        makeIssue({ detail: 'Literal value for object property', location: "statement 's p o'" }),
        makeIssue({
          detail: 'Duplicate preferred label for the same language',
          location: "resource 's', language 'en'",
        }),
      ]),
    );
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    const report = wrapper.find('section[aria-label="Validation report"]');
    expect(report.exists()).toBe(true);
    expect(report.find('[role="alert"]').text()).toBe('2 errors found');
    expect(report.text()).toContain('Literal value for object property');
    expect(report.text()).toContain("statement 's p o'");
    expect(report.text()).toContain('Duplicate preferred label for the same language');
    // The form stays open with the values entered.
    expect((wrapper.find('#name').element as HTMLInputElement).value).toBe('Health');
  });

  it('shows the problem detail on a 409 and keeps the values (D161)', async () => {
    mockedCreate.mockRejectedValue(apiError(409, "Vocabulary with name 'Health' already exists."));
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toContain(
      "Vocabulary with name 'Health' already exists.",
    );
    expect((wrapper.find('#name').element as HTMLInputElement).value).toBe('Health');
  });

  it('shows the problem detail when the server answers 413 (D76)', async () => {
    mockedCreate.mockRejectedValue(
      apiError(
        413,
        'Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB.',
      ),
    );
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toContain(
      'Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB.',
    );
  });

  it('shows the generic text with the detail on a 500 (D60)', async () => {
    mockedCreate.mockRejectedValue(apiError(500, 'boom'));
    const { wrapper } = await mountView(VocabularyCreateView, { route: '/vocabularies/new' });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    const alert = wrapper.find('[role="alert"]');
    expect(alert.text()).toContain('Something went wrong. Retry later or contact support.');
    expect(alert.text()).toContain('boom');
  });

  it('goes back to the list on Cancel', async () => {
    const { wrapper, router } = await mountView(VocabularyCreateView, {
      route: '/vocabularies/new',
    });
    await flushPromises();
    await findButton(wrapper, 'Cancel').trigger('click');
    await flushPromises();
    expect(router.currentRoute.value.path).toBe('/vocabularies');
  });
});
