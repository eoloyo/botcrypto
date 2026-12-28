import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mountWithRouter } from './helpers';
import type { VueWrapper } from '@vue/test-utils';

const mocks = vi.hoisted(() => ({
  createExternalVocabulary: vi.fn(),
  isAdmin: vi.fn(() => true),
}));

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>();
  return { ...actual, createExternalVocabulary: mocks.createExternalVocabulary };
});

vi.mock('../src/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth')>();
  return { ...actual, isAdmin: () => mocks.isAdmin() };
});

import ExternalVocabularyCreateView from '../src/views/ExternalVocabularyCreateView.vue';
import { ApiError } from '../src/api';
import { clearFlash, flash } from '../src/flash';

const validTurtle = '@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .';

async function chooseFile(wrapper: VueWrapper<any>, content = validTurtle) {
  const input = wrapper.get('#external-file');
  const file = new File([content], 'ext.ttl', { type: 'text/turtle' });
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true });
  await input.trigger('change');
  await flushPromises();
}

describe('ExternalVocabularyCreateView', () => {
  let wrapper: VueWrapper<any> | null = null;

  beforeEach(() => {
    vi.clearAllMocks();
    mocks.isAdmin.mockReturnValue(true);
    mocks.createExternalVocabulary.mockResolvedValue({
      name: 'ExtOne',
      namespaceUri: 'https://example.org/ext#',
      aliasUris: [],
    });
    clearFlash();
  });

  afterEach(() => {
    wrapper?.unmount();
    wrapper = null;
  });

  it('shows the D18 message to a viewer', async () => {
    mocks.isAdmin.mockReturnValue(false);
    const result = await mountWithRouter(
      ExternalVocabularyCreateView,
      '/external-vocabularies/new',
    );
    wrapper = result.wrapper;
    expect(wrapper.text()).toContain('You are not authorized to perform this action.');
    expect(wrapper.find('form').exists()).toBe(false);
  });

  it('validates name, namespace, aliases, description and file', async () => {
    const result = await mountWithRouter(
      ExternalVocabularyCreateView,
      '/external-vocabularies/new',
    );
    wrapper = result.wrapper;
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('Name is required.');
    expect(wrapper.text()).toContain('Namespace URI is required.');
    expect(wrapper.text()).toContain('Vocabulary file is required.');
    expect(mocks.createExternalVocabulary).not.toHaveBeenCalled();

    await wrapper.get('#external-name').setValue('ExtOne');
    await wrapper.get('#external-namespace').setValue('not-a-uri');
    await wrapper.get('#external-aliases').setValue('also-relative');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('Namespace URI must be an absolute URI.');
    expect(wrapper.text()).toContain('Each alias URI must be an absolute URI.');

    await wrapper.get('#external-namespace').setValue('https://example.org/ext#');
    await wrapper
      .get('#external-aliases')
      .setValue('https://example.org/ext#\nhttps://example.org/ext');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain(
      'Alias URIs must be unique and must differ from the namespace URI.',
    );
  });

  it('rejects more than 20 aliases', async () => {
    const result = await mountWithRouter(
      ExternalVocabularyCreateView,
      '/external-vocabularies/new',
    );
    wrapper = result.wrapper;
    const aliases = Array.from({ length: 21 }, (_, i) => `https://example.org/a${i}`).join('\n');
    await wrapper.get('#external-name').setValue('ExtOne');
    await wrapper.get('#external-namespace').setValue('https://example.org/ext#');
    await wrapper.get('#external-aliases').setValue(aliases);
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('At most 20 alias URIs are allowed.');
  });

  it('submits the form, sends aliases as repeated fields and flashes success', async () => {
    const result = await mountWithRouter(
      ExternalVocabularyCreateView,
      '/external-vocabularies/new',
    );
    wrapper = result.wrapper;
    await wrapper.get('#external-name').setValue('ExtOne');
    await wrapper.get('#external-namespace').setValue('https://example.org/ext#');
    await wrapper
      .get('#external-aliases')
      .setValue('https://example.org/alias1\n\nhttps://example.org/alias2');
    await wrapper.get('#external-description').setValue('Copy of external terms');
    await chooseFile(wrapper);
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(mocks.createExternalVocabulary).toHaveBeenCalledOnce();
    const form = mocks.createExternalVocabulary.mock.calls[0][0] as FormData;
    expect(form.get('name')).toBe('ExtOne');
    expect(form.get('namespaceUri')).toBe('https://example.org/ext#');
    expect(form.getAll('aliasUris')).toEqual([
      'https://example.org/alias1',
      'https://example.org/alias2',
    ]);
    expect(form.get('description')).toBe('Copy of external terms');
    expect(form.get('vocabularyFile')).toBeInstanceOf(File);
    expect(flash.success).toBe('External vocabulary ExtOne was registered.');
    expect(result.router.currentRoute.value.path).toBe('/external-vocabularies');
  });

  it('shows 400 reports, 409 details and 403 unauthorized answers', async () => {
    const result = await mountWithRouter(
      ExternalVocabularyCreateView,
      '/external-vocabularies/new',
    );
    wrapper = result.wrapper;
    await wrapper.get('#external-name').setValue('ExtOne');
    await wrapper.get('#external-namespace').setValue('https://example.org/ext#');
    await chooseFile(wrapper);

    mocks.createExternalVocabulary.mockRejectedValueOnce(
      new ApiError(400, {
        type: 'urn:problem-type:belgif:badRequest',
        detail: 'The input message is incorrect',
        issues: [
          { in: 'body', name: 'vocabularyFile', detail: 'Encountered invalid Turtle syntax' },
        ],
      }),
    );
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('1 error found');
    expect(wrapper.text()).toContain('Encountered invalid Turtle syntax');

    mocks.createExternalVocabulary.mockRejectedValueOnce(
      new ApiError(409, {
        type: 'urn:problem-type:simpl:conflict',
        detail: "An external vocabulary with name 'ExtOne' is already registered.",
      }),
    );
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain(
      "An external vocabulary with name 'ExtOne' is already registered.",
    );

    mocks.createExternalVocabulary.mockRejectedValueOnce(
      new ApiError(403, { type: 'urn:problem-type:simpl:forbidden' }),
    );
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('You are not authorized to perform this action.');
  });
});
