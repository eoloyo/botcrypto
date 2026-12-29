<script setup lang="ts">
// The create form (D13, D14, D18, D37, D60, D62, D76, D101, D141, D161).
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError, type Issue, type Problem } from '../api'
import type { VersionMetadata } from '../types'
import { TEXT, problemMessage } from '../texts'
import { isAdmin } from '../auth'
import { setFlash } from '../flash'
import {
  nameError,
  descriptionError,
  fileError,
  checkSyntax,
  checkSize,
  type SyntaxResult
} from '../turtle'
import FieldError from '../components/FieldError.vue'
import ValidationReport from '../components/ValidationReport.vue'

const router = useRouter()
const admin = isAdmin()

const name = ref('')
const description = ref('')
const file = ref<File | null>(null)

const nameErr = ref<string | null>(null)
const descriptionErr = ref<string | null>(null)
const fileErr = ref<string | null>(null)

const syntax = ref<SyntaxResult | null>(null)
const reportIssues = ref<Issue[] | null>(null)
const formError = ref<string | null>(null)
const submitting = ref(false)

const nameInput = ref<HTMLInputElement | null>(null)
const descriptionInput = ref<HTMLTextAreaElement | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)

// D62: Submit is disabled only while the upload check shows a syntax error or a refused file.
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
function validateDescription() {
  descriptionErr.value = descriptionError(description.value)
}
function validateFile() {
  fileErr.value = fileError(file.value) || (syntax.value && !syntax.value.ok ? fileNote.value : null)
}

async function submit() {
  reportIssues.value = null
  formError.value = null
  // D101: a click on Submit checks every field, touched or not.
  validateName()
  validateDescription()
  validateFile()
  const firstInvalid =
    nameErr.value ? nameInput.value : descriptionErr.value ? descriptionInput.value : fileErr.value ? fileInput.value : null
  if (firstInvalid) {
    firstInvalid.focus()
    return
  }
  const form = new FormData()
  form.append('name', name.value.trim())
  form.append('description', description.value.trim())
  // D32: the creation form has no change log field; the UI sends this fixed text.
  form.append('changelog', 'Initial version.')
  form.append('vocabularyFile', file.value as File)
  submitting.value = true
  try {
    const created = await api.postForm<VersionMetadata>('/vocabularies', form)
    setFlash({
      message: `Version ${created.version} of ${created.name} was created.`,
      warnings: created.validationWarnings || []
    })
    router.push(`/vocabularies/${encodeURIComponent(created.name)}`)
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


      <div class="mb-4">
        <label for="field-file" class="block text-sm font-medium">
          Vocabulary file <span aria-hidden="true">*</span>
        </label>
        <input
          id="field-file"
          ref="fileInput"
          type="file"
          accept=".ttl,text/turtle"
          aria-required="true"
          :aria-invalid="!!fileErr"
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
          @click="router.push('/vocabularies')"
        >
          Cancel
        </button>
      </div>
    </form>
  </div>
</template>
