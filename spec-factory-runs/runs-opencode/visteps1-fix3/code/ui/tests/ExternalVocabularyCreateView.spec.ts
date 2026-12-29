import { enableAutoUnmount, flushPromises } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import ExternalVocabularyCreateView from '@/views/ExternalVocabularyCreateView.vue';
import { createExternalVocabulary } from '@/api/endpoints';
import { flash } from '@/stores/flash';
import { resetAuth } from './authMock';
import { VALID_TURTLE, apiError, chooseFile, makeExternal, makeIssue, mountView } from './helpers';

vi.mock('@/auth', async () => await import('./authMock'));
vi.mock('@/api/endpoints', () => ({
  createExternalVocabulary: vi.fn(),
}));

enableAutoUnmount(afterEach);

const mockedCreate = vi.mocked(createExternalVocabulary);

async function fillValidForm(wrapper: Awaited<ReturnType<typeof mountView>>['wrapper']) {
  await wrapper.find('#name').setValue('DublinCore');
  await wrapper.find('#namespaceUri').setValue('http://purl.org/dc/terms');
  await chooseFile(wrapper, '#vocabularyFile', new File([VALID_TURTLE], 'dublincore.ttl'));
  await flushPromises();
}

describe('ExternalVocabularyCreateView (D210)', () => {
  beforeEach(() => {
    resetAuth();
    vi.clearAllMocks();
    flash.notice = null;
    flash.warnings = [];
    mockedCreate.mockResolvedValue(makeExternal());
  });

  it('shows the forbidden message to a viewer (D18, D210)', async () => {
    resetAuth(['GA_VOCABULARY_VIEWER']);
    const { wrapper } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toBe(
      'You are not authorized to perform this action.',
    );
    expect(wrapper.find('form').exists()).toBe(false);
  });

  it('has the decided fields of the registration form (D210)', async () => {
    const { wrapper } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    const labels = wrapper.findAll('label').map((label) => label.text());
    expect(labels).toEqual([
      'Name *',
      'Namespace URI *',
      'Alias URIs',
      'Description',
      'Vocabulary file *',
    ]);
  });

  it('checks every field on Submit and sends nothing (D101)', async () => {
    const { wrapper } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedCreate).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('Name is required.');
    expect(wrapper.text()).toContain('Namespace URI is required.');
    expect(wrapper.text()).toContain('Vocabulary file is required.');
  });

  it('refuses a namespace URI that is not absolute (D73)', async () => {
    const { wrapper } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    await wrapper.find('#namespaceUri').setValue('purl.org/dc');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('Namespace URI must be an absolute URI.');
    expect(mockedCreate).not.toHaveBeenCalled();
  });

  it('sends one aliasUris part per line and omits a blank description (D56, D148)', async () => {
    const { wrapper, router } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('#aliasUris').setValue('https://purl.org/dc/terms\nhttp://example.org/dc\n');
    await wrapper.find('#description').setValue('   ');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(mockedCreate).toHaveBeenCalledTimes(1);
    const formData = mockedCreate.mock.calls[0][0] as FormData;
    expect(formData.get('name')).toBe('DublinCore');
    expect(formData.get('namespaceUri')).toBe('http://purl.org/dc/terms');
    expect(formData.getAll('aliasUris')).toEqual([
      'https://purl.org/dc/terms',
      'http://example.org/dc',
    ]);
    expect(formData.get('description')).toBeNull();
    expect((formData.get('vocabularyFile') as File).name).toBe('dublincore.ttl');
    expect(router.currentRoute.value.path).toBe('/external-vocabularies');
    expect(flash.notice).toBe('External vocabulary DublinCore was registered.');
  });

  it('refuses a file over 5 MB and disables Submit (D76)', async () => {
    const { wrapper } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    await chooseFile(wrapper, '#vocabularyFile', new File([new Uint8Array(5242881)], 'big.ttl'));
    await flushPromises();
    expect(wrapper.text()).toContain('The file is larger than 5 MB.');
    const submit = wrapper.findAll('button').find((button) => button.text() === 'Submit');
    expect(submit?.attributes('disabled')).toBeDefined();
  });

  it('shows the validation report on a 400 with issues (D161)', async () => {
    mockedCreate.mockRejectedValue(
      apiError(400, 'The input message is incorrect', [
        makeIssue({ detail: 'Encountered invalid Turtle syntax.', location: 'line 3, column 14' }),
      ]),
    );
    const { wrapper } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    const report = wrapper.find('section[aria-label="Validation report"]');
    expect(report.exists()).toBe(true);
    expect(report.find('[role="alert"]').text()).toBe('1 error found');
    expect(report.text()).toContain('Encountered invalid Turtle syntax.');
    expect(report.text()).toContain('line 3, column 14');
  });

  it('shows the problem detail on a 409 (D161)', async () => {
    mockedCreate.mockRejectedValue(
      apiError(409, "An external vocabulary with name 'DublinCore' is already registered."),
    );
    const { wrapper } = await mountView(ExternalVocabularyCreateView, {
      route: '/external-vocabularies/new',
    });
    await flushPromises();
    await fillValidForm(wrapper);
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(wrapper.find('[role="alert"]').text()).toContain(
      "An external vocabulary with name 'DublinCore' is already registered.",
    );
  });
});
