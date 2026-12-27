<template>
  <section aria-labelledby="vocab-details-heading">
    <div class="mb-4">
      <RouterLink to="/vocabularies">Back to vocabulary list</RouterLink>
    </div>

    <div v-if="loading" class="card">Loading vocabulary details…</div>
    <div v-else-if="notFound" role="alert" class="alert">
      Vocabulary not found.
      <div class="mt-2"><RouterLink to="/vocabularies">Back to vocabulary list</RouterLink></div>
    </div>
    <div v-else-if="loadError" role="alert" class="alert">{{ loadError }}</div>

    <template v-else-if="vocab">
      <div class="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 id="vocab-details-heading" class="text-2xl font-semibold text-slate-900">
            {{ vocab.name }}
          </h1>
          <p class="mt-1 text-sm text-slate-700">Status: {{ statusLabel(vocab.status) }}</p>
          <p class="mt-1 text-slate-700">{{ vocab.description }}</p>
        </div>
        <div v-if="admin" class="flex gap-2">
          <RouterLink
            :to="`/vocabularies/${encodeURIComponent(vocab.name)}/versions/new`"
            class="btn"
          >
            Update
          </RouterLink>
          <button type="button" class="btn" @click="requestStatusChange">
            {{ vocab.status === 'ACTIVE' ? 'Deprecate' : 'Activate' }}
          </button>
        </div>
      </div>

      <div v-if="vocab.status === 'DEPRECATED'" role="status" class="warn mb-4">
        {{ DEPRECATED_VOCABULARY_TEXT }}
      </div>

      <div v-if="statusMessage" role="status" class="status-ok mb-4">{{ statusMessage }}</div>
      <div v-if="actionError" role="alert" class="alert mb-4">{{ actionError }}</div>

      <div v-if="showFlash" role="status" class="status-ok mb-4">
        {{ flash.successMessage }}
      </div>
      <ValidationWarnings v-if="showFlash" :warnings="flash.warnings" />

      <div class="card overflow-visible">
        <table class="table">
          <thead>
            <tr>
              <th>Version</th>
              <th>Status</th>
              <th>Date created</th>
              <th>Description</th>
              <th>Change log</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="row in versions"
              :key="row.version"
              :aria-current="isSelected(row.version) ? 'true' : undefined"
            >
              <td>
                <RouterLink :to="versionLink(row.version)">{{ row.version }}</RouterLink>
              </td>
              <td>
                <span>{{ statusLabel(row.status) }}</span>
                <template v-if="isEffectivelyDeprecated(row)">
                  <span class="block text-amber-800">{{ DEPRECATED_VERSION_TEXT }}</span>
                  <RouterLink
                    v-if="latestActiveLinkVisible(row)"
                    :to="versionLink(latestActiveVersion as number)"
                    class="block"
                  >
                    Latest ACTIVE version: {{ latestActiveVersion }}
                  </RouterLink>
                </template>
              </td>
              <td>{{ formatDateUtc(row.creationDate) }}</td>
              <td>{{ row.description }}</td>
              <td>{{ row.changelog }}</td>
              <td>
                <ActionMenu
                  :label="`Actions for version ${row.version}`"
                  :items="[
                    { label: 'Download', onSelect: () => void downloadVersion(row.version) },
                  ]"
                />
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <section
        v-if="panelData"
        role="region"
        :aria-label="`Version ${panelData.version}`"
        class="card mt-4"
      >
        <h2 class="text-xl font-semibold text-slate-900">Version {{ panelData.version }}</h2>
        <div v-if="isEffectivelyDeprecated(panelData)" class="warn mt-2">
          <span>{{ DEPRECATED_VERSION_TEXT }}</span>
          <RouterLink
            v-if="latestActiveLinkVisible(panelData)"
            :to="versionLink(latestActiveVersion as number)"
            class="ml-1"
          >
            Latest ACTIVE version: {{ latestActiveVersion }}
          </RouterLink>
        </div>
        <dl class="mt-3 grid gap-2 sm:grid-cols-2">
          <div>
            <dt class="font-semibold text-slate-700">Version</dt>
            <dd>{{ panelData.version }}</dd>
          </div>
          <div>
            <dt class="font-semibold text-slate-700">Status</dt>
            <dd>{{ statusLabel(panelData.status) }}</dd>
          </div>
          <div>
            <dt class="font-semibold text-slate-700">Date created</dt>
            <dd>{{ formatDateUtc(panelData.creationDate) }}</dd>
          </div>
          <div>
            <dt class="font-semibold text-slate-700">Creator</dt>
            <dd>{{ panelData.createdBy }}</dd>
          </div>
          <div class="sm:col-span-2">
            <dt class="font-semibold text-slate-700">Description</dt>
            <dd>{{ panelData.description }}</dd>
          </div>
          <div class="sm:col-span-2">
            <dt class="font-semibold text-slate-700">Change log</dt>
            <dd>{{ panelData.changelog }}</dd>
          </div>
        </dl>
        <div class="mt-4">
          <button type="button" class="btn-primary" @click="downloadVersion(panelData.version)">
            Download
          </button>
        </div>
      </section>

      <ConfirmDialog
        :open="confirmOpen"
        title="Update vocabulary status"
        :message="confirmMessage"
        @confirm="confirmStatusChange"
        @cancel="cancelStatusChange"
      />
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import ActionMenu from '../components/ActionMenu.vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'
import ValidationWarnings from '../components/ValidationWarnings.vue'
import {
  ApiError,
  getVersionContent,
  getVocabulary,
  getVocabularyVersion,
  getVocabularyVersions,
  triggerDownload,
  updateVocabularyStatus,
} from '../api'
import { isAdmin } from '../auth'
import { GENERIC_ERROR_TEXT, UNAUTHORIZED_MESSAGE, isForbidden, problemDetail } from '../errors'
import { flash } from '../flash'
import {
  DEPRECATED_VOCABULARY_TEXT,
  DEPRECATED_VERSION_TEXT,
  formatDateUtc,
  statusLabel,
} from '../format'
import type { VocabularyCategory, VocabularyMetadata } from '../types'

const route = useRoute()
const admin = computed(() => isAdmin())

const vocab = ref<VocabularyCategory | null>(null)
const versions = ref<VocabularyMetadata[]>([])
const panelFallback = ref<VocabularyMetadata | null>(null)
const loading = ref(false)
const loaded = ref(false)
const notFound = ref(false)
const loadError = ref('')
const actionError = ref('')
const statusMessage = ref('')
const confirmOpen = ref(false)

const routeName = computed(() => String(route.params.name ?? ''))
const selectedVersion = computed<number | null>(() => {
  const raw = route.params.version
  if (raw === undefined || raw === null || raw === '') return null
  const value = Number(raw)
  return Number.isInteger(value) && value > 0 ? value : null
})

const confirmMessage = computed(() => {
  if (!vocab.value) return ''
  const verb = vocab.value.status === 'ACTIVE' ? 'deprecate' : 'activate'
  return `Do you want to ${verb} '${vocab.value.name}'?`
})

const effectiveVersions = computed<VocabularyMetadata[]>(() => {
  if (!selectedVersion.value || !panelFallback.value) return versions.value
  if (versions.value.some((v) => v.version === panelFallback.value?.version)) return versions.value
  return [...versions.value, panelFallback.value]
})

const panelData = computed<VocabularyMetadata | null>(() => {
  if (selectedVersion.value === null) return null
  return effectiveVersions.value.find((v) => v.version === selectedVersion.value) ?? null
})

const latestActiveVersion = computed<number | null>(() => {
  let max: number | null = null
  for (const row of effectiveVersions.value) {
    if (row.status === 'ACTIVE' && (max === null || row.version > max)) max = row.version
  }
  return max
})

const showFlash = computed(() => {
  if (!flash.successMessage && flash.warnings.length === 0) return false
  return !flash.vocabularyName || flash.vocabularyName === routeName.value
})

function versionLink(version: number): string {
  return `/vocabularies/${encodeURIComponent(routeName.value)}/versions/${version}`
}

function isSelected(version: number): boolean {
  return selectedVersion.value === version
}

function isEffectivelyDeprecated(row: VocabularyMetadata): boolean {
  return row.status === 'DEPRECATED' || vocab.value?.status === 'DEPRECATED'
}

function latestActiveLinkVisible(row: VocabularyMetadata): boolean {
  if (vocab.value?.status !== 'ACTIVE') return false
  const latest = latestActiveVersion.value
  return latest !== null && latest !== row.version
}

async function loadAllVersions(name: string): Promise<VocabularyMetadata[]> {
  const first = await getVocabularyVersions(name, 1, 100)
  const all: VocabularyMetadata[] = [...(first.items ?? [])]
  for (let p = 2; p <= first.totalPages; p++) {
    const next = await getVocabularyVersions(name, p, 100)
    all.push(...(next.items ?? []))
  }
  return all
}

async function load(): Promise<void> {
  loading.value = true
  loaded.value = false
  notFound.value = false
  loadError.value = ''
  actionError.value = ''
  panelFallback.value = null
  const name = routeName.value
  try {
    const [v, allVersions] = await Promise.all([getVocabulary(name), loadAllVersions(name)])
    vocab.value = v
    versions.value = allVersions
  } catch (error) {
    vocab.value = null
    versions.value = []
    if (isForbidden(error)) {
      loadError.value = UNAUTHORIZED_MESSAGE
    } else if (error instanceof ApiError && error.status === 404) {
      notFound.value = true
    } else {
      const detail = problemDetail(error)
      loadError.value = `The version history could not be loaded.${detail ? ' ' + detail : ''}`
    }
  } finally {
    loading.value = false
    loaded.value = true
  }
}

async function ensureSelectedVersion(): Promise<void> {
  if (!loaded.value || loading.value || notFound.value || loadError.value) return
  const version = selectedVersion.value
  if (version === null) {
    panelFallback.value = null
    return
  }
  if (versions.value.some((row) => row.version === version)) {
    panelFallback.value = null
    return
  }
  try {
    panelFallback.value = await getVocabularyVersion(routeName.value, version)
  } catch (error) {
    panelFallback.value = null
    if (isForbidden(error)) actionError.value = UNAUTHORIZED_MESSAGE
    else if (!(error instanceof ApiError && error.status === 404)) {
      actionError.value = problemDetail(error)
    }
  }
}

async function downloadVersion(version: number): Promise<void> {
  actionError.value = ''
  try {
    const blob = await getVersionContent(routeName.value, version)
    await triggerDownload(blob, `${routeName.value}-v${version}.ttl`)
  } catch (error) {
    if (isForbidden(error)) actionError.value = UNAUTHORIZED_MESSAGE
    else actionError.value = problemDetail(error) || GENERIC_ERROR_TEXT
  }
}

function requestStatusChange(): void {
  actionError.value = ''
  confirmOpen.value = true
}

function cancelStatusChange(): void {
  confirmOpen.value = false
}

async function confirmStatusChange(): Promise<void> {
  confirmOpen.value = false
  if (!vocab.value) return
  const current = vocab.value
  const targetStatus = current.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE'
  actionError.value = ''
  try {
    const updated = await updateVocabularyStatus(current.name, targetStatus)
    vocab.value = updated
    const label = targetStatus === 'DEPRECATED' ? 'Deprecated' : 'Active'
    statusMessage.value = `Status of ${current.name} changed to ${label}.`
  } catch (error) {
    statusMessage.value = ''
    if (isForbidden(error)) {
      actionError.value = UNAUTHORIZED_MESSAGE
    } else if (error instanceof ApiError && error.status === 404) {
      const detail = problemDetail(error)
      actionError.value = `Vocabulary not found. The status was not changed.${detail ? ' ' + detail : ''}`
    } else if (error instanceof ApiError && (error.status === 500 || error.status === 503)) {
      const detail = problemDetail(error)
      actionError.value = `The vocabulary status could not be updated. ${GENERIC_ERROR_TEXT}${detail ? ' ' + detail : ''}`
    } else {
      actionError.value = problemDetail(error) || GENERIC_ERROR_TEXT
    }
  }
}

watch(
  () => route.params.name,
  () => {
    void load().then(() => ensureSelectedVersion())
  },
)

watch(
  () => route.params.version,
  () => {
    void ensureSelectedVersion()
  },
)

watch(loaded, (value) => {
  if (value) void ensureSelectedVersion()
})

onMounted(() => {
  void load().then(() => ensureSelectedVersion())
})
</script>
