import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { makeRouter } from './helpers'

const api = vi.hoisted(() => ({
  getVocabulary: vi.fn(),
  getVocabularyVersions: vi.fn(),
  getVocabularyVersion: vi.fn(),
  getVersionContent: vi.fn(),
  updateVocabularyStatus: vi.fn(),
  triggerDownload: vi.fn(),
}))
const auth = vi.hoisted(() => ({ isAdmin: vi.fn(() => true) }))

vi.mock('../src/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api')>()
  return { ...actual, ...api }
})
vi.mock('../src/auth', () => auth)

import { ApiError } from '../src/api'
import VocabularyDetailsView from '../src/views/VocabularyDetailsView.vue'

const vocab = {
  href: '/vocabularies/Alpha',
  contentHref: 'https://example/content/Alpha',
  name: 'Alpha',
  version: 2,
  description: 'Latest description',
  status: 'ACTIVE',
  createdBy: 'creator@example.com',
  creationDate: '2026-01-01T00:00:00Z',
  lastUpdateDate: '2026-01-02T00:00:00Z',
}
const versions = [
  {
    href: '/vocabularies/Alpha/versions/2',
    contentHref: 'https://example/content/Alpha/versions/2',
    latestVersionHref: '/vocabularies/Alpha/versions/2',
    name: 'Alpha',
    version: 2,
    description: 'v2',
    changelog: 'second',
    status: 'ACTIVE',
    createdBy: 'creator@example.com',
    creationDate: '2026-01-02T00:00:00Z',
    lastUpdateDate: '2026-01-02T00:00:00Z',
  },
  {
    href: '/vocabularies/Alpha/versions/1',
    contentHref: 'https://example/content/Alpha/versions/1',
    latestVersionHref: '/vocabularies/Alpha/versions/2',
    name: 'Alpha',
    version: 1,
    description: 'v1',
    changelog: 'first',
    status: 'DEPRECATED',
    createdBy: 'creator@example.com',
    creationDate: '2026-01-01T00:00:00Z',
    lastUpdateDate: '2026-01-02T00:00:00Z',
  },
]

describe('VocabularyDetailsView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.isAdmin.mockReturnValue(true)
    api.getVocabulary.mockResolvedValue(vocab)
    api.getVocabularyVersions.mockResolvedValue({
      page: 1,
      totalPages: 1,
      total: 2,
      pageSize: 100,
      items: versions,
    })
    api.getVersionContent.mockResolvedValue(new Blob(['turtle']))
  })

  it('shows version history and opens the selected version panel', async () => {
    const router = await makeRouter('/vocabularies/Alpha/versions/1')
    const wrapper = mount(VocabularyDetailsView, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.text()).toContain('Alpha')
    expect(wrapper.text()).toContain('Latest description')
    const headers = wrapper.findAll('th').map((th) => th.text().trim())
    expect(headers).toEqual([
      'Version',
      'Status',
      'Date created',
      'Description',
      'Change log',
      'Actions',
    ])
    const region = wrapper.find('[role="region"][aria-label="Version 1"]')
    expect(region.exists()).toBe(true)
    expect(region.text()).toContain('This version is deprecated.')
    const link = region.find('a[href="/vocabularies/Alpha/versions/2"]')
    expect(link.text()).toContain('Latest ACTIVE version: 2')
    expect(wrapper.find('tr[aria-current="true"]').text()).toContain('v1')
  })

  it('shows not found with a link back', async () => {
    api.getVocabulary.mockRejectedValue(
      new ApiError(404, { detail: "Vocabulary with name 'Missing' was not found." }, 'Not found'),
    )
    const router = await makeRouter('/vocabularies/Missing')
    const wrapper = mount(VocabularyDetailsView, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.text()).toContain('Vocabulary not found.')
    expect(wrapper.find('a[href="/vocabularies"]').exists()).toBe(true)
  })
})
