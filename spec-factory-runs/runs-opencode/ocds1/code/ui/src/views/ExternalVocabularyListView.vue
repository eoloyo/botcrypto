<template>
  <section aria-labelledby="external-list-heading">
    <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
      <h1 id="external-list-heading" class="text-2xl font-semibold text-slate-900">
        External vocabularies
      </h1>
      <RouterLink v-if="admin" to="/external-vocabularies/new" class="btn-primary">
        Register external vocabulary +
      </RouterLink>
    </div>

    <div v-if="externalFlash.successMessage" role="status" class="status-ok mb-4">
      {{ externalFlash.successMessage }}
    </div>
    <div v-if="statusMessage" role="status" class="status-ok mb-4">{{ statusMessage }}</div>
    <div v-if="actionError" role="alert" class="alert mb-4">{{ actionError }}</div>
    <div v-if="loadError" role="alert" class="alert mb-4">{{ loadError }}</div>

    <div v-if="loading" class="mb-4 text-sm text-slate-600">Loading external vocabularies…</div>

    <div v-if="!loading && !loadError && total === 0" class="card text-slate-700">
      No external vocabularies found.
    </div>

    <div v-if="!loadError && total > 0" class="card overflow-visible">
      <table class="table">
        <thead>
          <tr>
            <th>Name</th>
            <th>Namespace URI</th>
            <th>Alias URIs</th>
            <th>Description</th>
            <th>Created by</th>
            <th>Date created</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.name">
            <td>{{ row.name }}</td>
            <td>{{ row.namespaceUri }}</td>
            <td>{{ (row.aliasUris ?? []).join(', ') }}</td>
            <td>{{ row.description ?? '' }}</td>
            <td>{{ row.createdBy }}</td>
            <td>{{ formatDateUtc(row.creationDate) }}</td>
            <td>
              <div class="flex gap-2">
                <button type="button" class="btn" @click="downloadExternal(row.name)">
                  Download
                </button>
                <button v-if="admin" type="button" class="btn" @click="requestRemove(row)">
                  Remove
                </button>
              </div>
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
      title="Remove external vocabulary"
      :message="confirmMessage"
      @confirm="confirmRemove"
      @cancel="cancelRemove"
    />
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'
import {
  ApiError,
  deleteExternalVocabulary,
  getExternalVocabularyContent,
  listExternalVocabularies,
  triggerDownload,
} from '../api'
import { isAdmin } from '../auth'
import { GENERIC_ERROR_TEXT, UNAUTHORIZED_MESSAGE, isForbidden, problemDetail } from '../errors'
import { clearExternalFlash, externalFlash, hydrateExternalFlash } from '../flash'
import { formatDateUtc } from '../format'
import type { ExternalVocabulary } from '../types'

const admin = computed(() => isAdmin())
const items = ref<ExternalVocabulary[]>([])
const page = ref(1)
const pageSize = 20
const total = ref(0)
const totalPages = ref(0)
const loading = ref(false)
const loadError = ref('')
const actionError = ref('')
const statusMessage = ref('')
const confirmOpen = ref(false)
const pendingRemove = ref<ExternalVocabulary | null>(null)

const confirmMessage = computed(() =>
  pendingRemove.value ? `Do you want to remove '${pendingRemove.value.name}'?` : '',
)

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result = await listExternalVocabularies(page.value, pageSize)
    items.value = result.items ?? []
    total.value = result.total
    totalPages.value = result.totalPages
    if (result.page && result.page !== page.value) page.value = result.page
  } catch (error) {
    items.value = []
    total.value = 0
    totalPages.value = 0
    if (isForbidden(error)) loadError.value = UNAUTHORIZED_MESSAGE
    else {
      const detail = problemDetail(error)
      loadError.value = `The external vocabulary list could not be loaded.${detail ? ' ' + detail : ''}`
    }
  } finally {
    loading.value = false
  }
}

function changePage(next: number): void {
  if (next < 1 || next > totalPages.value) return
  page.value = next
  void load()
}

async function downloadExternal(name: string): Promise<void> {
  actionError.value = ''
  try {
    const blob = await getExternalVocabularyContent(name)
    await triggerDownload(blob, `${name}.ttl`)
  } catch (error) {
    if (isForbidden(error)) actionError.value = UNAUTHORIZED_MESSAGE
    else actionError.value = problemDetail(error) || GENERIC_ERROR_TEXT
  }
}

function requestRemove(row: ExternalVocabulary): void {
  actionError.value = ''
  pendingRemove.value = row
  confirmOpen.value = true
}

function cancelRemove(): void {
  confirmOpen.value = false
  pendingRemove.value = null
}

async function confirmRemove(): Promise<void> {
  const target = pendingRemove.value
  confirmOpen.value = false
  pendingRemove.value = null
  if (!target) return
  actionError.value = ''
  try {
    await deleteExternalVocabulary(target.name)
    statusMessage.value = `External vocabulary ${target.name} was removed.`
    await load()
  } catch (error) {
    statusMessage.value = ''
    if (isForbidden(error)) actionError.value = UNAUTHORIZED_MESSAGE
    else if (error instanceof ApiError && (error.status === 500 || error.status === 503)) {
      const detail = problemDetail(error)
      actionError.value = `${GENERIC_ERROR_TEXT}${detail ? ' ' + detail : ''}`
    } else {
      actionError.value = problemDetail(error) || GENERIC_ERROR_TEXT
    }
  }
}

onMounted(() => {
  hydrateExternalFlash()
  if (externalFlash.successMessage) {
    setTimeout(() => clearExternalFlash(), 10000)
  }
  void load()
})
</script>
