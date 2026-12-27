import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { makeRouter } from './helpers'

const api = vi.hoisted(() => ({
  createVocabulary: vi.fn(),
  createVocabularyVersion: vi.fn(),
  getVocabulary: vi.fn(),
  getVocabularyContent: vi.fn(),
}))
const auth = vi.hoisted(() => ({ isAdmin: vi.fn(() => true) }))

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>()
  return { ...actual, ...api }
})
vi.mock('../src/auth', () => auth)

import VocabularyFormView from '../src/views/VocabularyFormView.vue'

const created = {
  href: '/vocabularies/Created/versions/1',
  contentHref: 'https://example/content/Created/versions/1',
  latestVersionHref: '/vocabularies/Created/versions/1',
  name: 'Created',
  version: 1,
  description: 'New description',
  changelog: 'Initial version.',
  status: 'ACTIVE',
  createdBy: 'admin@example.com',
  creationDate: '2026-01-01T00:00:00Z',
  lastUpdateDate: '2026-01-01T00:00:00Z',
  validationWarnings: [],
}

describe('VocabularyFormView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.isAdmin.mockReturnValue(true)
    api.createVocabulary.mockResolvedValue(created)
  })

  it('validates fields on submit without sending and then creates', async () => {
    const router = await makeRouter('/vocabularies/new')
    const wrapper = mount(VocabularyFormView, {
      props: { mode: 'create' },
      global: { plugins: [router] },
      attachTo: document.body,
    })
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain('Name is required')
    expect(wrapper.text()).toContain('Description is required')
    expect(wrapper.text()).toContain('Vocabulary file is required')
    expect(api.createVocabulary).not.toHaveBeenCalled()
    await wrapper.find('#vocab-name').setValue('Created')
    await wrapper.find('#vocab-description').setValue('New description')
    const file = new File(['@prefix ex: <http://example.org/> .\nex:A a ex:B .\n'], 'created.ttl', {
      type: 'text/turtle',
    })
    const input = wrapper.find('input[type="file"]')
    Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
    await input.trigger('change')
    await new Promise((resolve) => setTimeout(resolve, 100))
    await flushPromises()
    expect(wrapper.text()).toContain('Syntax check passed.')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(api.createVocabulary).toHaveBeenCalledWith({
      name: 'Created',
      description: 'New description',
      file,
    })
    expect(router.currentRoute.value.path).toBe('/vocabularies/Created/versions/1')
    wrapper.unmount()
  })

  it('shows unauthorized on the form route for a viewer', async () => {
    auth.isAdmin.mockReturnValue(false)
    const router = await makeRouter('/vocabularies/new')
    const wrapper = mount(VocabularyFormView, {
      props: { mode: 'create' },
      global: { plugins: [router] },
    })
    expect(wrapper.text()).toContain('You are not authorized to perform this action.')
  })

  it('loads latest description and content in new version mode', async () => {
    api.getVocabulary.mockResolvedValue({
      href: '/vocabularies/Created',
      contentHref: 'https://example/content/Created',
      name: 'Created',
      version: 1,
      description: 'Current description',
      status: 'ACTIVE',
      createdBy: 'admin@example.com',
      creationDate: '2026-01-01T00:00:00Z',
      lastUpdateDate: '2026-01-01T00:00:00Z',
    })
    api.getVocabularyContent.mockResolvedValue(
      new Blob(['@prefix ex: <http://example.org/> .\nex:A a ex:B .\n']),
    )
    const router = await makeRouter('/vocabularies/Created/versions/new')
    const wrapper = mount(VocabularyFormView, {
      props: { mode: 'version', vocabularyName: 'Created' },
      global: { plugins: [router] },
    })
    await flushPromises()
    expect(wrapper.text()).toContain(
      'Submitting creates version 2 and deprecates every older ACTIVE version.',
    )
    expect((wrapper.find('#vocab-description').element as HTMLTextAreaElement).value).toBe(
      'Current description',
    )
    expect(wrapper.text()).toContain('Created.ttl (current content)')
  })
})
