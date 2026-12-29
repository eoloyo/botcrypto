<script setup lang="ts">
// The vocabulary list (D23, D34, D36, D60, D72, D75, D100, D115, D159, D163, D209).
import { ref, computed, onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError, formatDate, statusLabel, type Problem } from '../api'
import type { Page, VocabularyCategory } from '../types'
import { TEXT, problemText } from '../texts'
import { isAdmin } from '../auth'
import ActionsMenu from '../components/ActionsMenu.vue'
import type { MenuItem } from '../menu'
import ConfirmDialog from '../components/ConfirmDialog.vue'

const router = useRouter()
const admin = isAdmin()

const items = ref<VocabularyCategory[]>([])
const page = ref(1)
const totalPages = ref(1)
const total = ref(0)
const loading = ref(false)
const loadError = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const actionError = ref<string | null>(null)

const filterName = ref('')
const filterStatus = ref('')
const filterCreatedOn = ref('')
const sortField = ref('name')
const sortDescending = ref(false)

const dialogOpen = ref(false)
const dialogVocabulary = ref<VocabularyCategory | null>(null)

const deprecate = computed(() => dialogVocabulary.value?.status === 'ACTIVE')

let debounce: ReturnType<typeof setTimeout> | undefined
watch(filterName, () => {
  clearTimeout(debounce)
  debounce = setTimeout(() => {
    page.value = 1
    load()
  }, 300)
})
watch([filterStatus, filterCreatedOn], () => {
  page.value = 1
  load()
})

function applyFilters() {
  page.value = 1
  load()
}

function sortValue(field: string): string {
  return sortDescending.value ? `-${field}` : field
}

async function load() {
  loading.value = true
  loadError.value = null
  try {
    const params = new URLSearchParams()
    params.set('page', String(page.value))
    params.set('pageSize', '20')
    if (filterName.value.trim()) params.set('name', filterName.value.trim())
    if (filterStatus.value) params.set('status', filterStatus.value)
    if (filterCreatedOn.value) params.set('creationDate', filterCreatedOn.value)
    params.set('sort', sortValue(sortField.value))
    const result = await api.get<Page<VocabularyCategory>>(`/vocabularies?${params}`)
    items.value = result.items
    page.value = result.page
    totalPages.value = result.totalPages
    total.value = result.total
  } catch (e) {
    const problem = e instanceof ApiError ? e.problem : ({ status: 0 } as Problem)
    // D72, D34, D114: the D34 text followed by the problem detail, in one role alert.
    loadError.value = `${TEXT.listLoadError} ${problem.detail || ''}`.trim()
    items.value = []
  } finally {
    loading.value = false
  }
}

function toggleSort(field: string) {
  if (sortField.value === field) {
    sortDescending.value = !sortDescending.value
  } else {
    sortField.value = field
    sortDescending.value = false
  }
  page.value = 1
  load()
}

function ariaSort(field: string): string {
  if (sortField.value !== field) return 'none'
  return sortDescending.value ? 'descending' : 'ascending'
}

function menuItems(vocabulary: VocabularyCategory): MenuItem[] {
  const items: MenuItem[] = [
    { label: 'View vocabulary details', action: 'view' },
    { label: 'History', action: 'history' },
    { label: 'Download vocabulary', action: 'download' }
  ]
  if (admin) {
    items.push({ label: 'Update', action: 'update' })
    items.push({
      label: vocabulary.status === 'ACTIVE' ? 'Deprecate' : 'Activate',
      action: 'status'
    })
  }
  return items
}

async function onAction(vocabulary: VocabularyCategory, action: string) {
  actionError.value = null
  successMessage.value = null
  if (action === 'view') {
    router.push(`/vocabularies/${encodeURIComponent(vocabulary.name)}`)
  } else if (action === 'history') {
    router.push(`/vocabularies/${encodeURIComponent(vocabulary.name)}#versions`)
  } else if (action === 'download') {
    try {
      await api.download(`/content/${encodeURIComponent(vocabulary.name)}`, `${vocabulary.name}.ttl`)
    } catch (e) {
      actionError.value = problemText(e instanceof ApiError ? e.problem : ({ status: 0 } as Problem))
    }
  } else if (action === 'update') {
    router.push(`/vocabularies/${encodeURIComponent(vocabulary.name)}/versions/new`)
  } else if (action === 'status') {
    dialogVocabulary.value = vocabulary
    dialogOpen.value = true
  }
}

async function confirmStatusChange() {
  const vocabulary = dialogVocabulary.value
  dialogOpen.value = false
  if (!vocabulary) return
  const newStatus = vocabulary.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE'
  try {
    await api.patchJson(`/vocabularies/${encodeURIComponent(vocabulary.name)}`, { status: newStatus })
    successMessage.value = `Status of ${vocabulary.name} changed to ${statusLabel(newStatus)}.`
    actionError.value = null
    await load()
  } catch (e) {
    const problem = e instanceof ApiError ? e.problem : ({ status: 0 } as Problem)
    if (problem.status === 404) {
      actionError.value = `${TEXT.statusChangeFailed404} ${problem.detail || ''}`.trim()
    } else if (problem.status === 500 || problem.status === 503) {
      actionError.value = `${TEXT.statusChangeFailed} ${TEXT.genericError} ${problem.detail || ''}`.trim()
    } else {
      actionError.value = problemText(problem)
    }
    successMessage.value = null
  }
}

function previousPage() {
  if (page.value > 1) {
    page.value -= 1
    load()
  }
}

function nextPage() {
  if (page.value < totalPages.value) {
    page.value += 1
    load()
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="mb-4 flex flex-wrap items-end gap-4">
      <div>
        <label for="filter-name" class="block text-sm font-medium">Name contains</label>
        <input
          id="filter-name"
          v-model="filterName"
          type="text"
          class="mt-1 block w-56 rounded border border-gray-400 px-2 py-1"
        />
      </div>
      <div>
        <label for="filter-status" class="block text-sm font-medium">Vocabulary status</label>
        <select
          id="filter-status"
          v-model="filterStatus"
          class="mt-1 block w-40 rounded border border-gray-400 px-2 py-1"
        >
          <option value="">All</option>
          <option value="ACTIVE">Active</option>
          <option value="DEPRECATED">Deprecated</option>
        </select>
      </div>
      <div>
        <label for="filter-created" class="block text-sm font-medium">Created on</label>
        <input
          id="filter-created"
          v-model="filterCreatedOn"
          type="date"
          class="mt-1 block rounded border border-gray-400 px-2 py-1"
        />
      </div>
      <button
        type="button"
        class="rounded border border-gray-400 px-4 py-2 hover:bg-gray-100"
        @click="applyFilters"
      >
        Apply filters
      </button>
      <button
        v-if="admin"
        type="button"
        class="ml-auto rounded bg-blue-700 px-4 py-2 text-white hover:bg-blue-800"
        @click="router.push('/vocabularies/new')"
      >
        New Vocabulary +
      </button>
    </div>

    <p v-if="successMessage" role="status" class="mb-4 rounded border border-green-300 bg-green-50 p-3 text-green-800">
      {{ successMessage }}
    </p>
    <p v-if="actionError" role="alert" class="mb-4 rounded border border-red-300 bg-red-50 p-3 text-red-800">
      {{ actionError }}
    </p>
    <p v-if="loadError" role="alert" class="mb-4 rounded border border-red-300 bg-red-50 p-3 text-red-800">
      {{ loadError }}
    </p>

    <p v-if="!loading && !loadError && items.length === 0" class="py-8 text-center text-gray-600">
      {{ TEXT.listEmpty }}
    </p>

    <table v-if="items.length > 0" class="w-full border-collapse border border-gray-300 bg-white text-sm">
      <thead>
        <tr class="bg-gray-100 text-left">
          <th scope="col" class="border border-gray-300 px-3 py-2" :aria-sort="ariaSort('name')">
            <button type="button" class="font-semibold" @click="toggleSort('name')">
              Name
              <span v-if="sortField === 'name'" :class="sortDescending ? 'arrow-down' : 'arrow-up'" aria-hidden="true"></span>
            </button>
          </th>
          <th scope="col" class="border border-gray-300 px-3 py-2" :aria-sort="ariaSort('status')">
            <button type="button" class="font-semibold" @click="toggleSort('status')">
              Status
              <span v-if="sortField === 'status'" :class="sortDescending ? 'arrow-down' : 'arrow-up'" aria-hidden="true"></span>
            </button>
          </th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Latest version</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Description</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Creator</th>
          <th scope="col" class="border border-gray-300 px-3 py-2" :aria-sort="ariaSort('creationDate')">
            <button type="button" class="font-semibold" @click="toggleSort('creationDate')">
              Date created
              <span v-if="sortField === 'creationDate'" :class="sortDescending ? 'arrow-down' : 'arrow-up'" aria-hidden="true"></span>
            </button>
          </th>
          <th scope="col" class="border border-gray-300 px-3 py-2" :aria-sort="ariaSort('lastUpdated')">
            <button type="button" class="font-semibold" @click="toggleSort('lastUpdated')">
              Last updated
              <span v-if="sortField === 'lastUpdated'" :class="sortDescending ? 'arrow-down' : 'arrow-up'" aria-hidden="true"></span>
            </button>
          </th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Actions</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="vocabulary in items" :key="vocabulary.name" class="border-t border-gray-200">
          <td class="border border-gray-300 px-3 py-2">
            <RouterLink
              class="text-blue-700 underline"
              :to="`/vocabularies/${encodeURIComponent(vocabulary.name)}`"
              >{{ vocabulary.name }}</RouterLink
            >
          </td>
          <td class="border border-gray-300 px-3 py-2">
            <span>{{ statusLabel(vocabulary.status) }}</span>
            <span
              v-if="vocabulary.status === 'DEPRECATED'"
              role="img"
              :aria-label="TEXT.deprecatedVocabulary"
              :title="TEXT.deprecatedVocabulary"
              class="ml-1 inline-block h-4 w-4 rounded-full bg-amber-400 text-center text-xs font-bold leading-4 text-white"
              >!</span
            >
          </td>
          <td class="border border-gray-300 px-3 py-2">{{ vocabulary.version }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ vocabulary.description }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ vocabulary.createdBy }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ formatDate(vocabulary.creationDate) }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ formatDate(vocabulary.lastUpdateDate) }}</td>
          <td class="border border-gray-300 px-3 py-2">
            <ActionsMenu
              :label="`Actions for ${vocabulary.name}`"
              :items="menuItems(vocabulary)"
              @select="onAction(vocabulary, $event)"
            />
          </td>
        </tr>
      </tbody>
    </table>

    <div v-if="total > 0 || loading || loadError" class="mt-4 flex items-center gap-4">
      <button
        type="button"
        class="rounded border border-gray-400 px-3 py-1 disabled:opacity-40"
        :disabled="page <= 1"
        @click="previousPage"
      >
        Previous page
      </button>
      <span>Page {{ page }} of {{ totalPages }}</span>
      <button
        type="button"
        class="rounded border border-gray-400 px-3 py-1 disabled:opacity-40"
        :disabled="page >= totalPages"
        @click="nextPage"
      >
        Next page
      </button>
    </div>

    <ConfirmDialog
      :open="dialogOpen"
      title="Update vocabulary status"
      :text="
        dialogVocabulary
          ? deprecate
            ? `Do you want to deprecate '${dialogVocabulary.name}'?`
            : `Do you want to activate '${dialogVocabulary.name}'?`
          : ''
      "
      @confirm="confirmStatusChange"
      @cancel="dialogOpen = false"
    />
  </div>
</template>

<style scoped>
.arrow-up {
  display: inline-block;
  width: 0;
  height: 0;
  margin-left: 4px;
  border-left: 5px solid transparent;
  border-right: 5px solid transparent;
  border-bottom: 6px solid currentColor;
  vertical-align: middle;
}
.arrow-down {
  display: inline-block;
  width: 0;
  height: 0;
  margin-left: 4px;
  border-left: 5px solid transparent;
  border-right: 5px solid transparent;
  border-top: 6px solid currentColor;
  vertical-align: middle;
}
</style>
