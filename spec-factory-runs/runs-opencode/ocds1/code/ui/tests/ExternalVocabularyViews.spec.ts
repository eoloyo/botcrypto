import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { makeRouter } from './helpers'

const api = vi.hoisted(() => ({
  listExternalVocabularies: vi.fn(),
  registerExternalVocabulary: vi.fn(),
  deleteExternalVocabulary: vi.fn(),
  getExternalVocabularyContent: vi.fn(),
  triggerDownload: vi.fn(),
}))
const auth = vi.hoisted(() => ({ isAdmin: vi.fn(() => true) }))

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>()
  return { ...actual, ...api }
})
vi.mock('../src/auth', () => auth)

import ExternalVocabularyListView from '../src/views/ExternalVocabularyListView.vue'
import ExternalVocabularyFormView from '../src/views/ExternalVocabularyFormView.vue'

const item = {
  href: '/external-vocabularies/Ext',
  name: 'Ext',
  namespaceUri: 'http://example.org/ext#',
  aliasUris: ['http://example.org/ext-alias#'],
  description: 'External description',
  createdBy: 'admin@example.com',
  creationDate: '2026-01-02T03:04:00Z',
}

describe('external vocabulary screens', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.isAdmin.mockReturnValue(true)
    api.listExternalVocabularies.mockResolvedValue({
      page: 1,
      totalPages: 1,
      total: 1,
      pageSize: 20,
      items: [item],
    })
    api.deleteExternalVocabulary.mockResolvedValue(undefined)
    api.registerExternalVocabulary.mockResolvedValue(item)
  })

  it('lists external vocabularies and confirms removal', async () => {
    const router = await makeRouter('/external-vocabularies')
    const wrapper = mount(ExternalVocabularyListView, {
      global: { plugins: [router] },
      attachTo: document.body,
    })
    await flushPromises()
    expect(wrapper.findAll('th').map((th) => th.text())).toEqual([
      'Name',
      'Namespace URI',
      'Alias URIs',
      'Description',
      'Created by',
      'Date created',
      'Actions',
    ])
    expect(wrapper.text()).toContain('http://example.org/ext#')
    expect(wrapper.text()).toContain('Register external vocabulary +')
    const remove = wrapper.findAll('button').find((b) => b.text() === 'Remove')
    await remove!.trigger('click')
    expect(wrapper.find('dialog').text()).toContain("Do you want to remove 'Ext'?")
    const confirm = wrapper.findAll('dialog button').find((b) => b.text() === 'Confirm')
    await confirm!.trigger('click')
    await flushPromises()
    expect(api.deleteExternalVocabulary).toHaveBeenCalledWith('Ext')
    expect(wrapper.text()).toContain('External vocabulary Ext was removed.')
    wrapper.unmount()
  })

  it('validates required external form fields and registers', async () => {
    const router = await makeRouter('/external-vocabularies/new')
    const wrapper = mount(ExternalVocabularyFormView, {
      global: { plugins: [router] },
      attachTo: document.body,
    })
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain('Name is required')
    expect(wrapper.text()).toContain('Namespace URI is required')
    expect(wrapper.text()).toContain('Vocabulary file is required')
    expect(api.registerExternalVocabulary).not.toHaveBeenCalled()
    await wrapper.find('#external-name').setValue('ExtNew')
    await wrapper.find('#external-namespace').setValue('http://example.org/new#')
    const file = new File(['@prefix ex: <http://example.org/new#> .\nex:A a ex:B .\n'], 'e.ttl', {
      type: 'text/turtle',
    })
    const input = wrapper.find('input[type="file"]')
    Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
    await input.trigger('change')
    await new Promise((resolve) => setTimeout(resolve, 100))
    await flushPromises()
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(api.registerExternalVocabulary).toHaveBeenCalled()
    wrapper.unmount()
  })
})
