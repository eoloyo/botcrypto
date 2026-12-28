import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mountWithRouter } from './helpers';
import type { VueWrapper } from '@vue/test-utils';

const mocks = vi.hoisted(() => ({
  getVocabulary: vi.fn(),
  getVersion: vi.fn(),
  downloadVocabularyContent: vi.fn(),
  createVersion: vi.fn(),
  isAdmin: vi.fn(() => true),
}));

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>();
  return {
    ...actual,
    getVocabulary: mocks.getVocabulary,
    getVersion: mocks.getVersion,
    downloadVocabularyContent: mocks.downloadVocabularyContent,
    createVersion: mocks.createVersion,
  };
});

vi.mock('../src/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth')>();
  return { ...actual, isAdmin: () => mocks.isAdmin() };
});

import VocabularyVersionCreateView from '../src/views/VocabularyVersionCreateView.vue';
import { ApiError } from '../src/api';
import { clearFlash, flash } from '../src/flash';

const validTurtle = '@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .';

const vocab = {
  href: '/v1/vocabularies/Alpha',
  contentHref: '/v1/content/Alpha',
  name: 'Alpha',
  version: 1,
  description: 'Existing description',
  status: 'ACTIVE' as const,
  createdBy: 'admin@example.org',
  creationDate: '2026-11-20T10:15:00Z',
  lastUpdateDate: '2026-11-21T11:30:00Z',
};

const latest = {
  href: '/v1/vocabularies/Alpha/versions/1',
  contentHref: '/v1/content/Alpha/versions/1',
  latestVersionHref: '/v1/vocabularies/Alpha/versions/1',
  name: 'Alpha',
  version: 1,
  description: 'Existing description',
  changelog: 'Initial version.',
  status: 'ACTIVE' as const,
  createdBy: 'admin@example.org',
  creationDate: '2026-11-20T10:15:00Z',
  lastUpdateDate: '2026-11-21T11:30:00Z',
};

describe('VocabularyVersionCreateView', () => {
  let wrapper: VueWrapper<any> | null = null;

  beforeEach(() => {
    vi.clearAllMocks();
    mocks.isAdmin.mockReturnValue(true);
    mocks.getVocabulary.mockResolvedValue(vocab);
    mocks.getVersion.mockResolvedValue(latest);
    mocks.downloadVocabularyContent.mockResolvedValue(new Blob([validTurtle]));
    mocks.createVersion.mockResolvedValue({
      ...latest,
      version: 2,
      validationWarnings: [],
    });
    clearFlash();
  });

  afterEach(() => {
    wrapper?.unmount();
    wrapper = null;
  });

  it('pre-fills the latest description and content and shows the D46 line', async () => {
    const result = await mountWithRouter(
      VocabularyVersionCreateView,
      '/vocabularies/Alpha/versions/new',
    );
    wrapper = result.wrapper;
    expect(wrapper.text()).toContain('New version of Alpha');
    expect(wrapper.text()).toContain(
      'Submitting creates version 2 and deprecates every older ACTIVE version.',
    );
    expect((wrapper.get('#version-description').element as HTMLTextAreaElement).value).toBe(
      'Existing description',
    );
    expect(wrapper.text()).toContain('Alpha.ttl (current content)');
    expect(wrapper.text()).toContain('Syntax check passed.');
  });

  it('shows the D18 message to a viewer and no form', async () => {
    mocks.isAdmin.mockReturnValue(false);
    const result = await mountWithRouter(
      VocabularyVersionCreateView,
      '/vocabularies/Alpha/versions/new',
    );
    wrapper = result.wrapper;
    expect(wrapper.text()).toContain('You are not authorized to perform this action.');
    expect(wrapper.find('form').exists()).toBe(false);
  });

  it('shows the D35 not found message when the vocabulary is missing', async () => {
    mocks.getVocabulary.mockRejectedValue(
      new ApiError(404, { type: 'urn:problem-type:belgif:resourceNotFound' }),
    );
    const result = await mountWithRouter(
      VocabularyVersionCreateView,
      '/vocabularies/Missing/versions/new',
    );
    wrapper = result.wrapper;
    expect(wrapper.text()).toContain('Vocabulary not found.');
  });

  it('requires the change log, sends nothing and focuses the field', async () => {
    const result = await mountWithRouter(
      VocabularyVersionCreateView,
      '/vocabularies/Alpha/versions/new',
      { attachTo: document.body },
    );
    wrapper = result.wrapper;
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('Change log is required.');
    expect(mocks.createVersion).not.toHaveBeenCalled();
    expect(document.activeElement?.id).toBe('version-changelog');
  });

  it('submits description, changelog and the current content file', async () => {
    const result = await mountWithRouter(
      VocabularyVersionCreateView,
      '/vocabularies/Alpha/versions/new',
    );
    wrapper = result.wrapper;
    await wrapper.get('#version-changelog').setValue('Updated terms');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(mocks.createVersion).toHaveBeenCalledOnce();
    const [name, form] = mocks.createVersion.mock.calls[0] as [string, FormData];
    expect(name).toBe('Alpha');
    expect(form.get('description')).toBe('Existing description');
    expect(form.get('changelog')).toBe('Updated terms');
    expect(form.get('vocabularyFile')).toBeInstanceOf(File);
    expect(flash.success).toBe('Version 2 of Alpha was created.');
  });

  it('accepts a replacement file and blocks an invalid one', async () => {
    const result = await mountWithRouter(
      VocabularyVersionCreateView,
      '/vocabularies/Alpha/versions/new',
    );
    wrapper = result.wrapper;
    const input = wrapper.get('#version-file');
    const bad = new File(['not turtle @@@'], 'bad.ttl', { type: 'text/turtle' });
    Object.defineProperty(input.element, 'files', { value: [bad], configurable: true });
    await input.trigger('change');
    await flushPromises();
    expect(wrapper.text()).toContain('Syntax error on line');
    expect(wrapper.text()).toContain('bad.ttl');
    const submit = wrapper.findAll('button').find((b) => b.text() === 'Submit');
    expect(submit!.attributes('disabled')).toBeDefined();

    const good = new File([validTurtle], 'new.ttl', { type: 'text/turtle' });
    Object.defineProperty(input.element, 'files', { value: [good], configurable: true });
    await input.trigger('change');
    await flushPromises();
    expect(wrapper.text()).toContain('Syntax check passed.');
  });

  it('shows a 400 validation report and a 409 conflict detail', async () => {
    mocks.createVersion.mockRejectedValueOnce(
      new ApiError(400, {
        type: 'urn:problem-type:belgif:badRequest',
        detail: 'The input message is incorrect',
        issues: [
          { in: 'body', name: 'vocabularyFile', detail: 'Encountered invalid Turtle syntax' },
        ],
      }),
    );
    const result = await mountWithRouter(
      VocabularyVersionCreateView,
      '/vocabularies/Alpha/versions/new',
    );
    wrapper = result.wrapper;
    await wrapper.get('#version-changelog').setValue('Updated terms');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain('1 error found');
    expect(wrapper.text()).toContain('Encountered invalid Turtle syntax');

    mocks.createVersion.mockRejectedValueOnce(
      new ApiError(409, {
        type: 'urn:problem-type:simpl:conflict',
        detail: "Version 2 of vocabulary 'Alpha' already has this content and description.",
      }),
    );
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.text()).toContain(
      "Version 2 of vocabulary 'Alpha' already has this content and description.",
    );
  });
});
