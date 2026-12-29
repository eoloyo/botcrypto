<script setup lang="ts">
// The new version form, opened by the 'Update' action (D33, D46, D113, D180).
// Pre-filled with the latest version's description and content; the change log is empty and required.
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, ApiError, type Issue, type Problem } from '../api'
import type { VocabularyCategory, VersionMetadata } from '../types'
import { TEXT, problemMessage } from '../texts'
import { isAdmin } from '../auth'
import { setFlash } from '../flash'
import {
  descriptionError,
  changelogError,
  fileError,
  checkSyntax,
  checkSize,
  type SyntaxResult
} from '../turtle'
import FieldError from '../components/FieldError.vue'
import ValidationReport from '../components/ValidationReport.vue'

const route = useRoute()
const router = useRouter()
const admin = isAdmin()

const name = String(route.params.name || '')
const vocabulary = ref<VocabularyCategory | null>(null)
const notFound = ref(false)
const loadError = ref<string | null>(null)

const description = ref('')
const changelog = ref('')
const file = ref<File | null>(null)
const currentContent = ref<File | null>(null)

const descriptionErr = ref<string | null>(null)
const changelogErr = ref<string | null>(null)
const fileErr = ref<string | null>(null)

const syntax = ref<SyntaxResult | null>(null)
const reportIssues = ref<Issue[] | null>(null)
const formError = ref<string | null>(null)
const submitting = ref(false)

const descriptionInput = ref<HTMLTextAreaElement | null>(null)
const changelogInput = ref<HTMLTextAreaElement | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)

const latestVersion = computed(() => vocabulary.value?.version || 0)

const submitDisabled = computed(() => {
  const f = file.value
  if (!f) return false
  if (checkSize(f)) return true
  return syntax.value !== null && !syntax.value.ok
})

const fileNote = computed(() => {
  const f = file.value
  if (!f) return ''
  if (checkSize(f)) return TEXT.fileTooLarge
  if (!syntax.value) return ''
  if (syntax.value.ok) return TEXT.syntaxPassed
  const position =
    syntax.value.line !== undefined
      ? ` on line ${syntax.value.line}${syntax.value.column !== undefined ? `, column ${syntax.value.column}` : ''}`
      : ''
  return `Syntax error${position}: ${syntax.value.message}`
})

const fileLabel = computed(() => {
  if (file.value && currentContent.value && file.value === currentContent.value) {
    return `${name}.ttl (current content)`
  }
  return file.value ? file.value.name : ''
})

async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const chosen = input.files && input.files[0] ? input.files[0] : null
  if (!chosen) return
  file.value = chosen
  syntax.value = null
  fileErr.value = null
  const sizeIssue = checkSize(chosen)
  if (sizeIssue) {
    fileErr.value = sizeIssue
    return
  }
  syntax.value = await checkSyntax(chosen)
  if (!syntax.value.ok) fileErr.value = fileNote.value
}

function validateDescription() {
  descriptionErr.value = descriptionError(description.value)
}
function validateChangelog() {
  changelogErr.value = changelogError(changelog.value)
}
function validateFile() {
  fileErr.value = fileError(file.value) || (syntax.value && !syntax.value.ok ? fileNote.value : null)
}

async function submit() {
  reportIssues.value = null
  formError.value = null
  validateDescription()
  validateChangelog()
  validateFile()
  const firstInvalid = descriptionErr.value
    ? descriptionInput.value
    : changelogErr.value
      ? changelogInput.value
      : fileErr.value
        ? fileInput.value
        : null
  if (firstInvalid) {
    firstInvalid.focus()
    return
  }
  const form = new FormData()
  form.append('description', description.value.trim())
  form.append('changelog', changelog.value.trim())
  // D33: the UI always sends a file, the new one or the current content.
  form.append('vocabularyFile', file.value as File)
  submitting.value = true
  try {
    const created = await api.postForm<VersionMetadata>(
      `/vocabularies/${encodeURIComponent(name)}/versions`,
      form
    )
    setFlash({
      message: `Version ${created.version} of ${created.name} was created.`,
      warnings: created.validationWarnings || []
    })
    router.push(`/vocabularies/${encodeURIComponent(created.name)}/versions/${created.version}`)
  } catch (e) {
    const problem = e instanceof ApiError ? e.problem : ({ status: 0 } as Problem)
    if (problem.status === 400 && problem.issues && problem.issues.length > 0) {
      reportIssues.value = problem.issues
    } else {
      formError.value = problemMessage(problem)
    }
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  if (!admin) return
  try {
    vocabulary.value = await api.get<VocabularyCategory>(`/vocabularies/${encodeURIComponent(name)}`)
    description.value = vocabulary.value.description || ''
    const blob = await api.getBlob(`/content/${encodeURIComponent(name)}`)
    const current = new File([blob], `${name}.ttl`, { type: 'text/turtle' })
    currentContent.value = current
    file.value = current
    syntax.value = await checkSyntax(current)
  } catch (e) {
    const problem = e instanceof ApiError ? e.problem : ({ status: 0 } as Problem)
    if (problem.status === 404) notFound.value = true
    else loadError.value = problemMessage(problem)
  }
})
</script>

<template>
  <div>
    <p v-if="!admin" role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">
      {{ TEXT.notAuthorized }}
    </p>
    <div v-else-if="notFound" role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">
      <p>{{ TEXT.notFound }}</p>
      <RouterLink to="/vocabularies" class="text-blue-700 underline">{{ TEXT.backToList }}</RouterLink>
    </div>
    <p v-else-if="loadError" role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">
      {{ loadError }}
    </p>
    <form v-else-if="vocabulary" class="max-w-2xl" novalidate @submit.prevent="submit">
      <p class="mb-4 rounded border border-blue-200 bg-blue-50 p-3 text-sm text-blue-900">
        Submitting creates version {{ latestVersion + 1 }} and deprecates every older ACTIVE version.
      </p>
      <ValidationReport v-if="reportIssues" :issues="reportIssues" />
      <p v-if="formError" role="alert" class="mb-4 rounded border border-red-300 bg-red-50 p-3 text-red-800">
        {{ formError }}
      </p>

      <div class="mb-2">
        <label for="field-description" class="block text-sm font-medium">
          Description <span aria-hidden="true">*</span>
        </label>
        <textarea
          id="field-description"
          ref="descriptionInput"
          v-model="description"
          rows="3"
          aria-required="true"
          :aria-invalid="!!descriptionErr"
          class="mt-1 block w-full rounded border border-gray-400 px-2 py-1"
          @blur="validateDescription"
        ></textarea>
        <FieldError id="error-description" :message="descriptionErr" />
      </div>

      <div class="mb-2">
        <label for="field-changelog" class="block text-sm font-medium">
          Change log <span aria-hidden="true">*</span>
        </label>
        <textarea
          id="field-changelog"
          ref="changelogInput"
          v-model="changelog"
          rows="3"
          aria-required="true"
          :aria-invalid="!!changelogErr"
          class="mt-1 block w-full rounded border border-gray-400 px-2 py-1"
          @blur="validateChangelog"
        ></textarea>
        <FieldError id="error-changelog" :message="changelogErr" />
      </div>

      <div class="mb-4">
        <label for="field-file" class="block text-sm font-medium">
          Vocabulary file <span aria-hidden="true">*</span>
        </label>
        <input
          id="field-file"
          ref="fileInput"
          type="file"
          :aria-invalid="!!fileErr"
          accept=".ttl,text/turtle"
          aria-required="true"
          class="mt-1 block w-full"
          @change="onFileChange"
        />
        <p class="min-h-5 text-sm text-gray-700">{{ fileLabel }}</p>
        <p v-if="fileNote && !fileErr" role="status" class="min-h-5 text-sm text-gray-700">{{ fileNote }}</p>
        <FieldError id="error-file" :message="fileErr" />
      </div>

      <div class="flex gap-3">
        <button
          type="submit"
          class="rounded bg-blue-700 px-4 py-2 text-white hover:bg-blue-800 disabled:opacity-40"
          :disabled="submitDisabled || submitting"
        >
          Submit
        </button>
        <button
          type="button"
          class="rounded border border-gray-400 px-4 py-2 hover:bg-gray-100"
          @click="router.push(`/vocabularies/${encodeURIComponent(name)}`)"
        >
          Cancel
        </button>
      </div>
    </form>
    <p v-else class="py-8 text-center text-gray-600">Loading...</p>
  </div>
</template>
