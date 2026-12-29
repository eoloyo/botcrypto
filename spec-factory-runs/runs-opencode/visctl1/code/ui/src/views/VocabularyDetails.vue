<script setup lang="ts">
// The vocabulary details screen with the version history and the version panel
// (D3, D35, D36, D60, D72, D75, D113, D115, D163, D180, D209).
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, ApiError, formatDate, statusLabel, type Problem } from '../api'
import type { Page, VocabularyCategory, VersionMetadata } from '../types'
import { TEXT, problemText } from '../texts'
import { isAdmin } from '../auth'
import { takeFlash, type Flash } from '../flash'
import ActionsMenu from '../components/ActionsMenu.vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'
import WarningsPanel from '../components/WarningsPanel.vue'

const route = useRoute()
const router = useRouter()
const admin = isAdmin()

const name = computed(() => String(route.params.name || ''))
const selectedVersion = computed(() => {
  const v = route.params.version
  return v === undefined ? null : Number(v)
})

const vocabulary = ref<VocabularyCategory | null>(null)
const versions = ref<VersionMetadata[]>([])
const loading = ref(false)
const notFound = ref(false)
const loadError = ref<string | null>(null)
const flash = ref<Flash | null>(null)
const successMessage = ref<string | null>(null)
const actionError = ref<string | null>(null)

const dialogOpen = ref(false)

const deprecate = computed(() => vocabulary.value?.status === 'ACTIVE')
const vocabularyDeprecated = computed(() => vocabulary.value?.status === 'DEPRECATED')

// The latest ACTIVE version, used by the deprecated-version warning (D36).
const latestActiveVersion = computed(() => {
  const active = versions.value.filter((v) => v.status === 'ACTIVE')
  if (active.length === 0) return null
  return active.reduce((a, b) => (a.version > b.version ? a : b))
})

// D36, D64: the 'Latest ACTIVE version' line appears for a deprecated version of a
// vocabulary that is not itself deprecated, and never links to the version shown.
function showLatestActive(version: VersionMetadata): boolean {
  return (
    version.status === 'DEPRECATED' &&
    !vocabularyDeprecated.value &&
    latestActiveVersion.value !== null &&
    latestActiveVersion.value.version !== version.version
  )
}

const selected = computed(() =>
  selectedVersion.value === null
    ? null
    : versions.value.find((v) => v.version === selectedVersion.value) || null
)

function effectivelyDeprecated(version: VersionMetadata): boolean {
  return version.status === 'DEPRECATED' || vocabularyDeprecated.value
}

async function load() {
  loading.value = true
  notFound.value = false
  loadError.value = null
  try {
    vocabulary.value = await api.get<VocabularyCategory>(`/vocabularies/${encodeURIComponent(name.value)}`)
  } catch (e) {
    const problem = e instanceof ApiError ? e.problem : ({ status: 0 } as Problem)
    if (problem.status === 404) {
      notFound.value = true
    } else {
      loadError.value = `${TEXT.historyLoadError} ${problem.detail || ''}`.trim()
    }
    loading.value = false
    return
  }
  try {
    // D35: load with pageSize 100 and fetch further pages when total is higher.
    const all: VersionMetadata[] = []
    let pageNumber = 1
    let total = 0
    do {
      const result = await api.get<Page<VersionMetadata>>(
        `/vocabularies/${encodeURIComponent(name.value)}/versions?page=${pageNumber}&pageSize=100`
      )
      all.push(...result.items)
      total = result.total
      pageNumber += 1
    } while (all.length < total)
    versions.value = all
  } catch (e) {
    const problem = e instanceof ApiError ? e.problem : ({ status: 0 } as Problem)
    loadError.value = `${TEXT.historyLoadError} ${problem.detail || ''}`.trim()
  } finally {
    loading.value = false
  }
}

async function downloadVersion(version: VersionMetadata) {
  actionError.value = null
  try {
    await api.download(
      `/content/${encodeURIComponent(name.value)}/versions/${version.version}`,
      `${name.value}-v${version.version}.ttl`
    )
  } catch (e) {
    actionError.value = problemText(e instanceof ApiError ? e.problem : ({ status: 0 } as Problem))
  }
}

function onVersionAction(version: VersionMetadata, action: string) {
  if (action === 'download') downloadVersion(version)
}

async function confirmStatusChange() {
  const current = vocabulary.value
  dialogOpen.value = false
  if (!current) return
  const newStatus = current.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE'
  try {
    await api.patchJson(`/vocabularies/${encodeURIComponent(current.name)}`, { status: newStatus })
    successMessage.value = `Status of ${current.name} changed to ${statusLabel(newStatus)}.`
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

watch(
  () => route.params.version,
  () => {
    const f = takeFlash()
    if (f) flash.value = f
  }
)

onMounted(() => {
  flash.value = takeFlash()
  load()
})
</script>

<template>
  <div>
    <p class="mb-4">
      <RouterLink to="/vocabularies" class="text-blue-700 underline">{{ TEXT.backToList }}</RouterLink>
    </p>

    <div v-if="notFound" role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">
      <p>{{ TEXT.notFound }}</p>
      <RouterLink to="/vocabularies" class="text-blue-700 underline">{{ TEXT.backToList }}</RouterLink>
    </div>

    <template v-else-if="vocabulary">
      <p v-if="flash" role="status" class="mb-4 rounded border border-green-300 bg-green-50 p-3 text-green-800">
        {{ flash.message }}
      </p>
      <WarningsPanel v-if="flash && flash.warnings && flash.warnings.length > 0" :warnings="flash.warnings" />

      <p
        v-if="vocabularyDeprecated"
        role="status"
        class="mb-4 rounded border border-amber-300 bg-amber-50 p-3 text-amber-800"
      >
        {{ TEXT.deprecatedVocabulary }}
      </p>
      <p v-if="successMessage" role="status" class="mb-4 rounded border border-green-300 bg-green-50 p-3 text-green-800">
        {{ successMessage }}
      </p>
      <p v-if="actionError" role="alert" class="mb-4 rounded border border-red-300 bg-red-50 p-3 text-red-800">
        {{ actionError }}
      </p>
      <p v-if="loadError" role="alert" class="mb-4 rounded border border-red-300 bg-red-50 p-3 text-red-800">
        {{ loadError }}
      </p>

      <section class="mb-6 rounded border border-gray-300 bg-white p-4">
        <h2 class="text-lg font-semibold">{{ vocabulary.name }}</h2>
        <p class="text-sm text-gray-700">
          Status: <span class="font-medium">{{ statusLabel(vocabulary.status) }}</span>
        </p>
        <p class="mt-1">{{ vocabulary.description }}</p>
        <div v-if="admin" class="mt-3 flex gap-3">
          <button
            type="button"
            class="rounded border border-gray-400 px-3 py-1 hover:bg-gray-100"
            @click="router.push(`/vocabularies/${encodeURIComponent(vocabulary.name)}/versions/new`)"
          >
            Update
          </button>
          <button
            type="button"
            class="rounded border border-gray-400 px-3 py-1 hover:bg-gray-100"
            @click="dialogOpen = true"
          >
            {{ deprecate ? 'Deprecate' : 'Activate' }}
          </button>
        </div>
      </section>

      <h2 id="versions" class="mb-2 text-lg font-semibold">Version history</h2>
      <table class="w-full border-collapse border border-gray-300 bg-white text-sm">
        <thead>
          <tr class="bg-gray-100 text-left">
            <th scope="col" class="border border-gray-300 px-3 py-2">Version</th>
            <th scope="col" class="border border-gray-300 px-3 py-2">Status</th>
            <th scope="col" class="border border-gray-300 px-3 py-2">Date created</th>
            <th scope="col" class="border border-gray-300 px-3 py-2">Description</th>
            <th scope="col" class="border border-gray-300 px-3 py-2">Change log</th>
            <th scope="col" class="border border-gray-300 px-3 py-2">Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="version in versions"
            :key="version.version"
            class="border-t border-gray-200"
            :aria-current="selectedVersion === version.version ? 'true' : undefined"
          >
            <td class="border border-gray-300 px-3 py-2">
              <RouterLink
                class="text-blue-700 underline"
                :to="`/vocabularies/${encodeURIComponent(name)}/versions/${version.version}`"
                >{{ version.version }}</RouterLink
              >
            </td>
            <td class="border border-gray-300 px-3 py-2">
              <span>{{ statusLabel(version.status) }}</span>
              <div v-if="effectivelyDeprecated(version)" class="mt-1 text-amber-700">
                <p>{{ TEXT.deprecatedVersion }}</p>
                <p v-if="showLatestActive(version)">
                  <RouterLink
                    class="text-blue-700 underline"
                    :to="`/vocabularies/${encodeURIComponent(name)}/versions/${latestActiveVersion!.version}`"
                    >Latest ACTIVE version: {{ latestActiveVersion!.version }}</RouterLink
                  >
                </p>
              </div>
            </td>
            <td class="border border-gray-300 px-3 py-2">{{ formatDate(version.creationDate) }}</td>
            <td class="border border-gray-300 px-3 py-2">{{ version.description }}</td>
            <td class="border border-gray-300 px-3 py-2">{{ version.changelog }}</td>
            <td class="border border-gray-300 px-3 py-2">
              <ActionsMenu
                :label="`Actions for version ${version.version}`"
                :items="[{ label: 'Download', action: 'download' }]"
                @select="onVersionAction(version, $event)"
              />
            </td>
          </tr>
        </tbody>
      </table>

      <section
        v-if="selected"
        :aria-label="`Version ${selected.version}`"
        class="mt-6 rounded border border-gray-300 bg-white p-4"
      >
        <h2 class="text-lg font-semibold">Version {{ selected.version }}</h2>
        <dl class="mt-2 grid grid-cols-1 gap-2 text-sm sm:grid-cols-2">
          <div>
            <dt class="font-medium">Status</dt>
            <dd>
              {{ statusLabel(selected.status) }}
              <span v-if="effectivelyDeprecated(selected)" class="ml-2 text-amber-700">{{ TEXT.deprecatedVersion }}</span>
              <span v-if="showLatestActive(selected)" class="ml-2 text-amber-700">
                <RouterLink
                  class="text-blue-700 underline"
                  :to="`/vocabularies/${encodeURIComponent(name)}/versions/${latestActiveVersion!.version}`"
                  >Latest ACTIVE version: {{ latestActiveVersion!.version }}</RouterLink
                >
              </span>
            </dd>
          </div>
          <div>
            <dt class="font-medium">Date created</dt>
            <dd>{{ formatDate(selected.creationDate) }}</dd>
          </div>
          <div>
            <dt class="font-medium">Creator</dt>
            <dd>{{ selected.createdBy }}</dd>
          </div>
          <div class="sm:col-span-2">
            <dt class="font-medium">Description</dt>
            <dd>{{ selected.description }}</dd>
          </div>
          <div class="sm:col-span-2">
            <dt class="font-medium">Change log</dt>
            <dd>{{ selected.changelog }}</dd>
          </div>
        </dl>
        <button
          type="button"
          class="mt-4 rounded border border-gray-400 px-3 py-1 hover:bg-gray-100"
          @click="downloadVersion(selected)"
        >
          Download
        </button>
      </section>
    </template>

    <p v-else-if="loading" class="py-8 text-center text-gray-600">Loading...</p>

    <ConfirmDialog
      :open="dialogOpen"
      title="Update vocabulary status"
      :text="
        vocabulary
          ? deprecate
            ? `Do you want to deprecate '${vocabulary.name}'?`
            : `Do you want to activate '${vocabulary.name}'?`
          : ''
      "
      @confirm="confirmStatusChange"
      @cancel="dialogOpen = false"
    />
  </div>
</template>
