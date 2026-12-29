<script setup lang="ts">
// The register external vocabulary form (D13, D30, D37, D56, D210).
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError, type Issue, type Problem } from '../api'
import type { ExternalVocabulary } from '../types'
import { TEXT, problemMessage } from '../texts'
import { isAdmin } from '../auth'
import { setFlash } from '../flash'
import {
  nameError,
  descriptionError,
  fileError,
  absoluteUriError,
  checkSyntax,
  checkSize,
  type SyntaxResult
} from '../turtle'
import FieldError from '../components/FieldError.vue'
import ValidationReport from '../components/ValidationReport.vue'

const router = useRouter()
const admin = isAdmin()

const name = ref('')
const namespaceUri = ref('')
const aliasUris = ref('')
const description = ref('')
const file = ref<File | null>(null)

const nameErr = ref<string | null>(null)
const namespaceErr = ref<string | null>(null)
const aliasErr = ref<string | null>(null)
const descriptionErr = ref<string | null>(null)
const fileErr = ref<string | null>(null)

const syntax = ref<SyntaxResult | null>(null)
const reportIssues = ref<Issue[] | null>(null)
const formError = ref<string | null>(null)
const submitting = ref(false)

const nameInput = ref<HTMLInputElement | null>(null)
const namespaceInput = ref<HTMLInputElement | null>(null)
const aliasInput = ref<HTMLTextAreaElement | null>(null)
const descriptionInput = ref<HTMLTextAreaElement | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)

const submitDisabled = computed(() => {
  if (!file.value) return false
  if (checkSize(file.value)) return true
  return syntax.value !== null && !syntax.value.ok
})

const fileNote = computed(() => {
  if (!file.value) return ''
  if (checkSize(file.value)) return TEXT.fileTooLarge
  if (!syntax.value) return ''
  if (syntax.value.ok) return TEXT.syntaxPassed
  const position =
    syntax.value.line !== undefined
      ? ` on line ${syntax.value.line}${syntax.value.column !== undefined ? `, column ${syntax.value.column}` : ''}`
      : ''
  return `Syntax error${position}: ${syntax.value.message}`
})

function aliasList(): string[] {
  return aliasUris.value
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
}

async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const chosen = input.files && input.files[0] ? input.files[0] : null
  file.value = chosen
  syntax.value = null
  fileErr.value = null
  if (chosen) {
    const sizeIssue = checkSize(chosen)
    if (sizeIssue) {
      fileErr.value = sizeIssue
      return
    }
    syntax.value = await checkSyntax(chosen)
    if (!syntax.value.ok) fileErr.value = fileNote.value
  }
}

function validateName() {
  nameErr.value = nameError(name.value)
}
function validateNamespace() {
  namespaceErr.value = absoluteUriError(namespaceUri.value, 'Namespace URI', true)
}
function validateAliases() {
  const aliases = aliasList()
  if (aliases.length > 20) {
    aliasErr.value = 'Alias URIs must be at most 20.'
    return
  }
  for (const alias of aliases) {
    const issue = absoluteUriError(alias, 'Alias URIs', false)
    if (issue) {
      aliasErr.value = issue
      return
    }
  }
  aliasErr.value = null
}
function validateDescription() {
  descriptionErr.value = descriptionError(description.value, false)
}
function validateFile() {
  fileErr.value = fileError(file.value) || (syntax.value && !syntax.value.ok ? fileNote.value : null)
}

async function submit() {
  reportIssues.value = null
  formError.value = null
  validateName()
  validateNamespace()
  validateAliases()
  validateDescription()
  validateFile()
  const firstInvalid = nameErr.value
    ? nameInput.value
    : namespaceErr.value
      ? namespaceInput.value
      : aliasErr.value
        ? aliasInput.value
        : descriptionErr.value
          ? descriptionInput.value
          : fileErr.value
            ? fileInput.value
            : null
  if (firstInvalid) {
    firstInvalid.focus()
    return
  }
  const form = new FormData()
  form.append('name', name.value.trim())
  form.append('namespaceUri', namespaceUri.value.trim())
  for (const alias of aliasList()) form.append('aliasUris', alias)
  if (description.value.trim()) form.append('description', description.value.trim())
  form.append('vocabularyFile', file.value as File)
  submitting.value = true
  try {
    const created = await api.postForm<ExternalVocabulary>('/external-vocabularies', form)
    setFlash({ message: `External vocabulary ${created.name} was registered.` })
    router.push('/external-vocabularies')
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
</script>

<template>
  <div>
    <p v-if="!admin" role="alert" class="rounded border border-red-300 bg-red-50 p-4 text-red-800">
      {{ TEXT.notAuthorized }}
    </p>
    <form v-else class="max-w-2xl" novalidate @submit.prevent="submit">
      <ValidationReport v-if="reportIssues" :issues="reportIssues" />
      <p v-if="formError" role="alert" class="mb-4 rounded border border-red-300 bg-red-50 p-3 text-red-800">
        {{ formError }}
      </p>

      <div class="mb-2">
        <label for="field-name" class="block text-sm font-medium">
          Name <span aria-hidden="true">*</span>
        </label>
        <input
          id="field-name"
          ref="nameInput"
          v-model="name"
          type="text"
          aria-required="true"
          :aria-invalid="!!nameErr"
          class="mt-1 block w-full rounded border border-gray-400 px-2 py-1"
          @blur="validateName"
        />
        <FieldError id="error-name" :message="nameErr" />
      </div>

      <div class="mb-2">
        <label for="field-namespace" class="block text-sm font-medium">
          Namespace URI <span aria-hidden="true">*</span>
        </label>
        <input
          id="field-namespace"
          ref="namespaceInput"
          v-model="namespaceUri"
          type="text"
          aria-required="true"
          :aria-invalid="!!namespaceErr"
          class="mt-1 block w-full rounded border border-gray-400 px-2 py-1"
          @blur="validateNamespace"
        />
        <FieldError id="error-namespace" :message="namespaceErr" />
      </div>

      <div class="mb-2">
        <label for="field-aliases" class="block text-sm font-medium">Alias URIs</label>
        <textarea
          id="field-aliases"
          ref="aliasInput"
          v-model="aliasUris"
          rows="3"
          :aria-invalid="!!aliasErr"
          class="mt-1 block w-full rounded border border-gray-400 px-2 py-1"
          placeholder="One URI per line"
          @blur="validateAliases"
        ></textarea>
        <FieldError id="error-aliases" :message="aliasErr" />
      </div>

      <div class="mb-2">
        <label for="field-description" class="block text-sm font-medium">Description</label>
        <textarea
          id="field-description"
          ref="descriptionInput"
          v-model="description"
          rows="3"
          :aria-invalid="!!descriptionErr"
          class="mt-1 block w-full rounded border border-gray-400 px-2 py-1"
          @blur="validateDescription"
        ></textarea>
        <FieldError id="error-description" :message="descriptionErr" />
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
          @click="router.push('/external-vocabularies')"
        >
          Cancel
        </button>
      </div>
    </form>
  </div>
</template>
