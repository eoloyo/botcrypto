<template>
  <section aria-labelledby="vocab-list-heading">
    <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
      <h1 id="vocab-list-heading" class="text-2xl font-semibold text-slate-900">Vocabularies</h1>
      <RouterLink v-if="admin" to="/vocabularies/new" class="btn-primary">
        New Vocabulary +
      </RouterLink>
    </div>

    <div class="card mb-4">
      <div class="grid gap-3 md:grid-cols-3">
        <div>
          <label for="filter-name" class="label">Name contains</label>
          <input
            id="filter-name"
            v-model="nameFilter"
            type="text"
            class="input"
            autocomplete="off"
            @input="onNameInput"
            @change="onNameChange"
          />
        </div>
        <div>
          <label for="filter-status" class="label">Vocabulary status</label>
          <select id="filter-status" v-model="statusFilter" class="input" @change="onStatusChange">
            <option value="">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="DEPRECATED">Deprecated</option>
          </select>
        </div>
        <div>
          <label for="filter-created" class="label">Created on</label>
          <input
            id="filter-created"
            v-model="creationDateFilter"
            type="date"
            class="input"
            @change="onDateChange"
          />
        </div>
      </div>
    </div>

    <div v-if="statusMessage" role="status" class="status-ok mb-4">{{ statusMessage }}</div>
    <div v-if="statusError" role="alert" class="alert mb-4">{{ statusError }}</div>
    <div v-if="loadError" role="alert" class="alert mb-4">{{ loadError }}</div>

    <div v-if="loading" class="mb-4 text-sm text-slate-600">Loading vocabularies…</div>

    <div v-if="!loading && !loadError && total === 0" class="card text-slate-700">
      No vocabularies found.
    </div>

    <div v-if="!loadError && total > 0" class="card overflow-visible">
      <table class="table">
        <thead>
          <tr>
            <th :aria-sort="ariaSort('name')">
              <button type="button" class="font-semibold" @click="toggleSort('name')">
                Name <span aria-hidden="true">{{ sortArrow('name') }}</span>
              </button>
            </th>
            <th :aria-sort="ariaSort('status')">
              <button type="button" class="font-semibold" @click="toggleSort('status')">
                Status <span aria-hidden="true">{{ sortArrow('status') }}</span>
              </button>
            </th>
            <th>Latest version</th>
            <th>Description</th>
            <th>Creator</th>
            <th :aria-sort="ariaSort('creationDate')">
              <button type="button" class="font-semibold" @click="toggleSort('creationDate')">
                Date created <span aria-hidden="true">{{ sortArrow('creationDate') }}</span>
              </button>
            </th>
            <th :aria-sort="ariaSort('lastUpdated')">
              <button type="button" class="font-semibold" @click="toggleSort('lastUpdated')">
                Last updated <span aria-hidden="true">{{ sortArrow('lastUpdated') }}</span>
              </button>
            </th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.name">
            <td>{{ row.name }}</td>
            <td>
              <span>{{ statusLabel(row.status) }}</span>
              <span
                v-if="row.status === 'DEPRECATED'"
                role="img"
                :aria-label="DEPRECATED_VOCABULARY_TEXT"
                :title="DEPRECATED_VOCABULARY_TEXT"
                class="ml-1 text-amber-600"
              >
                ⚠
              </span>
            </td>
            <td>{{ row.version }}</td>
            <td>{{ row.description }}</td>
            <td>{{ row.createdBy }}</td>
            <td>{{ formatDateUtc(row.creationDate) }}</td>
            <td>{{ formatDateUtc(row.lastUpdateDate) }}</td>
            <td>
              <ActionMenu :label="`Actions for ${row.name}`" :items="rowMenuItems(row)" />
            </td>
          </tr>
        </tbody>
      </table>

      <div class="mt-4 flex flex-wrap items-center gap-3">
        <button
          type="button"
          class="btn"
          :disabled="page <= 1 || loading"
          @click="changePage(page - 1)"
        >
          Previous page
        </button>
        <button
          type="button"
          class="btn"
          :disabled="page >= totalPages || loading"
          @click="changePage(page + 1)"
        >
          Next page
        </button>
        <span>Page {{ page }} of {{ totalPages }}</span>
      </div>
    </div>

    <ConfirmDialog
      :open="confirmOpen"
      title="Update vocabulary status"
      :message="confirmMessage"
      @confirm="confirmStatusChange"
      @cancel="cancelStatusChange"
    />
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import ActionMenu, { type ActionMenuItem } from '../components/ActionMenu.vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'
import {
  getVocabularyContent,
  listVocabularies,
  triggerDownload,
  updateVocabularyStatus,
} from '../api'
import { isAdmin } from '../auth'
import { ApiError } from '../api'
import { GENERIC_ERROR_TEXT, UNAUTHORIZED_MESSAGE, isForbidden, problemDetail } from '../errors'
import { DEPRECATED_VOCABULARY_TEXT, formatDateUtc, statusLabel } from '../format'
import type { VocabularyCategory } from '../types'

const router = useRouter()
const admin = computed(() => isAdmin())

const items = ref<VocabularyCategory[]>([])
const page = ref(1)
const pageSize = 20
const total = ref(0)
const totalPages = ref(0)
const sort = ref('name')
const nameFilter = ref('')
const statusFilter = ref('')
const creationDateFilter = ref('')
const loading = ref(false)
const loadError = ref('')
const statusError = ref('')
const statusMessage = ref('')

const confirmOpen = ref(false)
const pendingVocabulary = ref<VocabularyCategory | null>(null)

let nameTimer: ReturnType<typeof setTimeout> | null = null

const confirmMessage = computed(() => {
  const vocab = pendingVocabulary.value
  if (!vocab) return ''
  const verb = vocab.status === 'ACTIVE' ? 'deprecate' : 'activate'
  return `Do you want to ${verb} '${vocab.name}'?`
})

function activeField(): string {
  return sort.value.startsWith('-') ? sort.value.slice(1) : sort.value
}

function ariaSort(field: string): 'ascending' | 'descending' | 'none' {
  if (activeField() !== field) return 'none'
  return sort.value.startsWith('-') ? 'descending' : 'ascending'
}

function sortArrow(field: string): string {
  if (activeField() !== field) return ''
  return sort.value.startsWith('-') ? '↓' : '↑'
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result = await listVocabularies({
      page: page.value,
      pageSize,
      sort: sort.value,
      name: nameFilter.value || undefined,
      status: statusFilter.value || undefined,
      creationDate: creationDateFilter.value || undefined,
    })
    items.value = result.items ?? []
    total.value = result.total
    totalPages.value = result.totalPages
    if (result.page && result.page !== page.value) page.value = result.page
  } catch (error) {
    items.value = []
    total.value = 0
    totalPages.value = 0
    if (isForbidden(error)) {
      loadError.value = UNAUTHORIZED_MESSAGE
    } else {
      const detail = problemDetail(error)
      loadError.value = `The vocabulary list could not be loaded.${detail ? ' ' + detail : ''}`
    }
  } finally {
    loading.value = false
  }
}

function toggleSort(field: string): void {
  if (activeField() === field) {
    sort.value = sort.value.startsWith('-') ? field : `-${field}`
  } else {
    sort.value = field
  }
  page.value = 1
  void load()
}

function onNameInput(): void {
  if (nameTimer) clearTimeout(nameTimer)
  nameTimer = setTimeout(() => {
    page.value = 1
    void load()
  }, 250)
}

function onNameChange(): void {
  if (nameTimer) clearTimeout(nameTimer)
  page.value = 1
  void load()
}

function onStatusChange(): void {
  page.value = 1
  void load()
}

function onDateChange(): void {
  page.value = 1
  void load()
}

function changePage(next: number): void {
  if (next < 1 || next > totalPages.value) return
  page.value = next
  void load()
}

function openDetails(name: string): void {
  void router.push(`/vocabularies/${encodeURIComponent(name)}`)
}

function openUpdate(name: string): void {
  void router.push(`/vocabularies/${encodeURIComponent(name)}/versions/new`)
}

async function downloadLatest(name: string): Promise<void> {
  statusError.value = ''
  try {
    const blob = await getVocabularyContent(name)
    await triggerDownload(blob, `${name}.ttl`)
  } catch (error) {
    if (isForbidden(error)) statusError.value = UNAUTHORIZED_MESSAGE
    else statusError.value = problemDetail(error) || GENERIC_ERROR_TEXT
  }
}

function requestStatusChange(vocab: VocabularyCategory): void {
  statusError.value = ''
  pendingVocabulary.value = vocab
  confirmOpen.value = true
}

function cancelStatusChange(): void {
  confirmOpen.value = false
  pendingVocabulary.value = null
}

async function confirmStatusChange(): Promise<void> {
  const vocab = pendingVocabulary.value
  confirmOpen.value = false
  pendingVocabulary.value = null
  if (!vocab) return
  const targetStatus = vocab.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE'
  statusError.value = ''
  try {
    await updateVocabularyStatus(vocab.name, targetStatus)
    const label = targetStatus === 'DEPRECATED' ? 'Deprecated' : 'Active'
    statusMessage.value = `Status of ${vocab.name} changed to ${label}.`
    await load()
  } catch (error) {
    statusMessage.value = ''
    if (isForbidden(error)) {
      statusError.value = UNAUTHORIZED_MESSAGE
    } else if (error instanceof ApiError && error.status === 404) {
      const detail = problemDetail(error)
      statusError.value = `Vocabulary not found. The status was not changed.${detail ? ' ' + detail : ''}`
    } else if (error instanceof ApiError && (error.status === 500 || error.status === 503)) {
      const detail = problemDetail(error)
      statusError.value = `The vocabulary status could not be updated. ${GENERIC_ERROR_TEXT}${detail ? ' ' + detail : ''}`
    } else {
      statusError.value = problemDetail(error) || GENERIC_ERROR_TEXT
    }
  }
}

function rowMenuItems(row: VocabularyCategory): ActionMenuItem[] {
  const menu: ActionMenuItem[] = [
    { label: 'View vocabulary details', onSelect: () => openDetails(row.name) },
    { label: 'History', onSelect: () => openDetails(row.name) },
    { label: 'Download vocabulary', onSelect: () => void downloadLatest(row.name) },
  ]
  if (admin.value) {
    menu.push({ label: 'Update', onSelect: () => openUpdate(row.name) })
    menu.push({
      label: row.status === 'ACTIVE' ? 'Deprecate' : 'Activate',
      onSelect: () => requestStatusChange(row),
    })
  }
  return menu
}

onMounted(() => void load())
</script>
