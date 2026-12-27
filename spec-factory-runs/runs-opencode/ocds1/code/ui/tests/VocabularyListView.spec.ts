import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { makeRouter } from './helpers'

const api = vi.hoisted(() => ({
  listVocabularies: vi.fn(),
  updateVocabularyStatus: vi.fn(),
  getVocabularyContent: vi.fn(),
  triggerDownload: vi.fn(),
}))
const auth = vi.hoisted(() => ({ isAdmin: vi.fn(() => true) }))

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>()
  return { ...actual, ...api }
})
vi.mock('../src/auth', () => auth)

import VocabularyListView from '../src/views/VocabularyListView.vue'

const page = {
  page: 1,
  totalPages: 1,
  total: 2,
  pageSize: 20,
  items: [
    {
      href: '/vocabularies/Alpha',
      contentHref: 'https://example/content/Alpha',
      name: 'Alpha',
      version: 2,
      description: 'Alpha description',
      status: 'ACTIVE',
      createdBy: 'ga-admin@example.com',
      creationDate: '2026-01-02T03:04:00Z',
      lastUpdateDate: '2026-01-03T04:05:00Z',
    },
    {
      href: '/vocabularies/Beta',
      contentHref: 'https://example/content/Beta',
      name: 'Beta',
      version: 1,
      description: 'Beta description',
      status: 'DEPRECATED',
      createdBy: 'ga-admin@example.com',
      creationDate: '2026-01-04T05:06:00Z',
      lastUpdateDate: '2026-01-04T05:06:00Z',
    },
  ],
}

describe('VocabularyListView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.isAdmin.mockReturnValue(true)
    api.listVocabularies.mockResolvedValue(page)
    api.updateVocabularyStatus.mockResolvedValue({ ...page.items[0], status: 'DEPRECATED' })
  })

  it('shows the decided columns, rows and admin actions', async () => {
    const router = await makeRouter()
    const wrapper = mount(VocabularyListView, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.findAll('th').map((th) => th.text().replace(/[↑↓]/g, '').trim())).toEqual([
      'Name',
      'Status',
      'Latest version',
      'Description',
      'Creator',
      'Date created',
      'Last updated',
      'Actions',
    ])
    expect(wrapper.text()).toContain('Alpha')
    expect(wrapper.text()).toContain('2026-01-02 03:04 UTC')
    expect(
      wrapper
        .find('[aria-label="This vocabulary is deprecated. Its use is discouraged."]')
        .exists(),
    ).toBe(true)
    expect(wrapper.find('a[href="/vocabularies/new"]').text()).toBe('New Vocabulary +')
    expect(wrapper.find('th[aria-sort="ascending"]').text()).toContain('Name')
  })

  it('asks for confirmation before changing status and sends PATCH on confirm', async () => {
    const router = await makeRouter()
    const wrapper = mount(VocabularyListView, {
      global: { plugins: [router] },
      attachTo: document.body,
    })
    await flushPromises()
    await wrapper.find('button[aria-label="Actions for Alpha"]').trigger('click')
    const deprecate = wrapper.findAll('[role="menuitem"]').find((b) => b.text() === 'Deprecate')
    expect(deprecate).toBeTruthy()
    await deprecate!.trigger('click')
    expect(wrapper.find('dialog').text()).toContain("Do you want to deprecate 'Alpha'?")
    expect(api.updateVocabularyStatus).not.toHaveBeenCalled()
    const cancel = wrapper.findAll('dialog button').find((b) => b.text() === 'Cancel')
    await cancel!.trigger('click')
    await flushPromises()
    expect(api.updateVocabularyStatus).not.toHaveBeenCalled()
    await wrapper.find('button[aria-label="Actions for Alpha"]').trigger('click')
    const deprecate2 = wrapper.findAll('[role="menuitem"]').find((b) => b.text() === 'Deprecate')
    await deprecate2!.trigger('click')
    const confirm = wrapper.findAll('dialog button').find((b) => b.text() === 'Confirm')
    await confirm!.trigger('click')
    await flushPromises()
    expect(api.updateVocabularyStatus).toHaveBeenCalledWith('Alpha', 'DEPRECATED')
    expect(wrapper.text()).toContain('Status of Alpha changed to Deprecated.')
    wrapper.unmount()
  })

  it('hides admin actions for a viewer', async () => {
    auth.isAdmin.mockReturnValue(false)
    const router = await makeRouter()
    const wrapper = mount(VocabularyListView, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.find('a[href="/vocabularies/new"]').exists()).toBe(false)
    await wrapper.find('button[aria-label="Actions for Alpha"]').trigger('click')
    const labels = wrapper.findAll('[role="menuitem"]').map((b) => b.text())
    expect(labels).toEqual(['View vocabulary details', 'History', 'Download vocabulary'])
  })
})
