<script setup lang="ts">
// The external vocabularies screen (D210): list, register, remove, download.
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError, formatDate, type Problem } from '../api'
import type { ExternalVocabulary, Page } from '../types'
import { TEXT, problemMessage } from '../texts'
import { isAdmin } from '../auth'
import { takeFlash, setFlash } from '../flash'
import ConfirmDialog from '../components/ConfirmDialog.vue'

const router = useRouter()
const admin = isAdmin()

const items = ref<ExternalVocabulary[]>([])
const page = ref(1)
const totalPages = ref(1)
const loading = ref(false)
const loadError = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const actionError = ref<string | null>(null)

const dialogOpen = ref(false)
const dialogVocabulary = ref<ExternalVocabulary | null>(null)

async function load() {
  loading.value = true
  loadError.value = null
  try {
    const result = await api.get<Page<ExternalVocabulary>>(
      `/external-vocabularies?page=${page.value}&pageSize=20`
    )
    items.value = result.items
    page.value = result.page
    totalPages.value = result.totalPages
  } catch (e) {
    const problem = e instanceof ApiError ? e.problem : ({ status: 0 } as Problem)
    loadError.value = `${TEXT.externalListLoadError} ${problemMessage(problem)}`.trim()
    items.value = []
  } finally {
    loading.value = false
  }
}

async function download(external: ExternalVocabulary) {
  actionError.value = null
  successMessage.value = null
  try {
    await api.download(`/external-vocabularies/${encodeURIComponent(external.name)}/content`, `${external.name}.ttl`)
  } catch (e) {
    actionError.value = problemMessage(e instanceof ApiError ? e.problem : ({ status: 0 } as Problem))
  }
}

function askRemove(external: ExternalVocabulary) {
  actionError.value = null
  successMessage.value = null
  dialogVocabulary.value = external
  dialogOpen.value = true
}

async function confirmRemove() {
  const external = dialogVocabulary.value
  dialogOpen.value = false
  if (!external) return
  try {
    await api.delete(`/external-vocabularies/${encodeURIComponent(external.name)}`)
    setFlash({ message: `External vocabulary ${external.name} was removed.` })
    successMessage.value = `External vocabulary ${external.name} was removed.`
    actionError.value = null
    await load()
  } catch (e) {
    actionError.value = problemMessage(e instanceof ApiError ? e.problem : ({ status: 0 } as Problem))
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

onMounted(() => {
  const flash = takeFlash()
  if (flash) successMessage.value = flash.message
  load()
})
</script>

<template>
  <div>
    <div class="mb-4 flex items-center">
      <button
        v-if="admin"
        type="button"
        class="ml-auto rounded bg-blue-700 px-4 py-2 text-white hover:bg-blue-800"
        @click="router.push('/external-vocabularies/new')"
      >
        Register external vocabulary +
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
      {{ TEXT.externalListEmpty }}
    </p>

    <table v-if="items.length > 0" class="w-full border-collapse border border-gray-300 bg-white text-sm">
      <thead>
        <tr class="bg-gray-100 text-left">
          <th scope="col" class="border border-gray-300 px-3 py-2">Name</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Namespace URI</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Alias URIs</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Description</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Created by</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Date created</th>
          <th scope="col" class="border border-gray-300 px-3 py-2">Actions</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="external in items" :key="external.name" class="border-t border-gray-200">
          <td class="border border-gray-300 px-3 py-2">{{ external.name }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ external.namespaceUri }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ (external.aliasUris || []).join(', ') }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ external.description }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ external.createdBy }}</td>
          <td class="border border-gray-300 px-3 py-2">{{ formatDate(external.creationDate) }}</td>
          <td class="border border-gray-300 px-3 py-2">
            <div class="flex gap-2">
              <button
                type="button"
                class="rounded border border-gray-400 px-3 py-1 hover:bg-gray-100"
                @click="download(external)"
              >
                Download
              </button>
              <button
                v-if="admin"
                type="button"
                class="rounded border border-gray-400 px-3 py-1 hover:bg-gray-100"
                @click="askRemove(external)"
              >
                Remove
              </button>
            </div>
          </td>
        </tr>
      </tbody>
    </table>

    <div class="mt-4 flex items-center gap-4">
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
      title="Remove external vocabulary"
      :text="dialogVocabulary ? `Do you want to remove '${dialogVocabulary.name}'?` : ''"
      @confirm="confirmRemove"
      @cancel="dialogOpen = false"
    />
  </div>
</template>
