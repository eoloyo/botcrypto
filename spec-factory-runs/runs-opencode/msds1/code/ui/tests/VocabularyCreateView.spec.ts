import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mountWithRouter } from './helpers';

const mocks = vi.hoisted(() => ({
  createVocabulary: vi.fn(),
  isAdmin: vi.fn(() => true),
}));

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>();
  return { ...actual, createVocabulary: mocks.createVocabulary };
});

vi.mock('../src/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth')>();
  return { ...actual, isAdmin: () => mocks.isAdmin() };
});

import VocabularyCreateView from '../src/views/VocabularyCreateView.vue';
import { ApiError } from '../src/api';
import { clearFlash, flash } from '../src/flash';
import { FILE_TOO_LARGE_TEXT } from '../src/forms';
import type { VueWrapper } from '@vue/test-utils';

async function chooseFile(wrapper: VueWrapper<any>, content: string, name = 'vocab.ttl') {
  const input = wrapper.get('#vocabulary-file');
  const file = new File([content], name, { type: 'text/turtle' });
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true });
  await input.trigger('change');
  await flushPromises();
}

const validTurtle = '@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .';

describe('VocabularyCreateView', () => {
  let wrapper: VueWrapper<any> | null = null;

  beforeEach(() => {
    vi.clearAllMocks();
    mocks.isAdmin.mockReturnValue(true);
    mocks.createVocabulary.mockResolvedValue({
      name: 'Alpha',
      version: 1,
      validationWarnings: [],
    });
    clearFlash();
  });

  afterEach(() => {
    wrapper?.unmount();
    wrapper = null;
  });

  it('shows the D18 unauthorized message to a viewer and no form', async () => {
    mocks.isAdmin.mockReturnValue(false);
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new');
    wrapper = result.wrapper;
    expect(wrapper.text()).toContain('You are not authorized to perform this action.');
    expect(wrapper.find('form').exists()).toBe(false);
  });

  it('validates all fields on submit, focuses the first error and sends nothing', async () => {
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new', {
      attachTo: document.body,
    });
    wrapper = result.wrapper;
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('Name is required.');
    expect(wrapper.text()).toContain('Description is required.');
    expect(wrapper.text()).toContain('Vocabulary file is required.');
    expect(mocks.createVocabulary).not.toHaveBeenCalled();
    expect(document.activeElement?.id).toBe('vocabulary-name');
  });

  it('blocks Submit for an oversized file with the D76 message', async () => {
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new');
    wrapper = result.wrapper;
    const input = wrapper.get('#vocabulary-file');
    const large = new File([new Uint8Array(5242881)], 'large.ttl', { type: 'text/turtle' });
    Object.defineProperty(input.element, 'files', { value: [large], configurable: true });
    await input.trigger('change');
    await flushPromises();
    expect(wrapper.text()).toContain(FILE_TOO_LARGE_TEXT);
    const submit = wrapper.findAll('button').find((b) => b.text() === 'Submit');
    expect(submit!.attributes('disabled')).toBeDefined();
  });

  it('blocks Submit on a browser syntax error', async () => {
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new');
    wrapper = result.wrapper;
    await chooseFile(wrapper, 'not turtle @@@', 'bad.ttl');
    expect(wrapper.text()).toContain('Syntax error on line');
    const submit = wrapper.findAll('button').find((b) => b.text() === 'Submit');
    expect(submit!.attributes('disabled')).toBeDefined();
  });

  it('submits the form and routes to the details page with a flash', async () => {
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new');
    wrapper = result.wrapper;
    await wrapper.get('#vocabulary-name').setValue('Alpha');
    await wrapper.get('#vocabulary-description').setValue('A vocabulary');
    await chooseFile(wrapper, validTurtle);
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(mocks.createVocabulary).toHaveBeenCalledOnce();
    const form = mocks.createVocabulary.mock.calls[0][0] as FormData;
    expect(form.get('name')).toBe('Alpha');
    expect(form.get('description')).toBe('A vocabulary');
    expect(form.get('changelog')).toBe('Initial version.');
    expect(form.get('vocabularyFile')).toBeInstanceOf(File);
    expect(flash.success).toBe('Version 1 of Alpha was created.');
    expect(result.router.currentRoute.value.path).toBe('/vocabularies/Alpha');
  });

  it('shows a 400 validation report above the form', async () => {
    mocks.createVocabulary.mockRejectedValue(
      new ApiError(400, {
        type: 'urn:problem-type:belgif:badRequest',
        detail: 'The input message is incorrect',
        issues: [
          { in: 'body', name: 'vocabularyFile', detail: 'Encountered invalid Turtle syntax' },
        ],
        truncated: true,
      }),
    );
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new');
    wrapper = result.wrapper;
    await wrapper.get('#vocabulary-name').setValue('Alpha');
    await wrapper.get('#vocabulary-description').setValue('A vocabulary');
    await chooseFile(wrapper, validTurtle);
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('1 error found');
    expect(wrapper.text()).toContain('Encountered invalid Turtle syntax');
    expect(wrapper.text()).toContain('The report was truncated to the first 1000 errors.');
  });

  it('shows the server 409 detail and keeps the form open (D161)', async () => {
    mocks.createVocabulary.mockRejectedValue(
      new ApiError(409, {
        type: 'urn:problem-type:simpl:conflict',
        detail: "Vocabulary with name 'Alpha' already exists.",
      }),
    );
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new');
    wrapper = result.wrapper;
    await wrapper.get('#vocabulary-name').setValue('Alpha');
    await wrapper.get('#vocabulary-description').setValue('A vocabulary');
    await chooseFile(wrapper, validTurtle);
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain("Vocabulary with name 'Alpha' already exists.");
    expect((wrapper.get('#vocabulary-name').element as HTMLInputElement).value).toBe('Alpha');
  });

  it('shows the D18 unauthorized text when the API answers 403', async () => {
    mocks.createVocabulary.mockRejectedValue(
      new ApiError(403, { type: 'urn:problem-type:simpl:forbidden' }),
    );
    const result = await mountWithRouter(VocabularyCreateView, '/vocabularies/new');
    wrapper = result.wrapper;
    await wrapper.get('#vocabulary-name').setValue('Alpha');
    await wrapper.get('#vocabulary-description').setValue('A vocabulary');
    await chooseFile(wrapper, validTurtle);
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('You are not authorized to perform this action.');
  });
});
