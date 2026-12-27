<template>
  <section aria-labelledby="external-form-heading">
    <div class="mb-4">
      <RouterLink to="/external-vocabularies" class="text-sm"
        >Back to external vocabularies</RouterLink
      >
      <h1 id="external-form-heading" class="mt-2 text-2xl font-semibold text-slate-900">
        Register external vocabulary
      </h1>
    </div>

    <div v-if="!admin" role="alert" class="alert">
      You are not authorized to perform this action.
    </div>

    <form v-else ref="formRef" class="card" novalidate @submit.prevent="onSubmit">
      <ValidationReport
        v-if="validationIssues.length > 0"
        :issues="validationIssues"
        :truncated="validationTruncated"
      />
      <div v-if="formError" role="alert" class="alert mb-4">{{ formError }}</div>

      <div class="mb-3">
        <div class="label">
          <label for="external-name">Name</label> <span aria-hidden="true">*</span>
        </div>
        <input
          id="external-name"
          v-model="name"
          type="text"
          class="input"
          aria-required="true"
          :aria-invalid="nameError ? 'true' : undefined"
          aria-describedby="nameError ? 'external-name-error' : undefined"
          @blur="onNameBlur"
          @input="touched.name && validateField('name')"
        />
        <div id="external-name-error" class="min-h-[1.25rem]">
          <p v-if="nameError" class="field-error">{{ nameError }}</p>
        </div>
      </div>

      <div class="mb-3">
        <div class="label">
          <label for="external-namespace">Namespace URI</label> <span aria-hidden="true">*</span>
        </div>
        <input
          id="external-namespace"
          v-model="namespaceUri"
          type="text"
          class="input"
          aria-required="true"
          :aria-invalid="namespaceUriError ? 'true' : undefined"
          aria-describedby="namespaceUriError ? 'external-namespace-error' : undefined"
          @blur="onNamespaceBlur"
          @input="touched.namespaceUri && validateField('namespaceUri')"
        />
        <div id="external-namespace-error" class="min-h-[1.25rem]">
          <p v-if="namespaceUriError" class="field-error">{{ namespaceUriError }}</p>
        </div>
      </div>

      <div class="mb-3">
        <label for="external-aliases" class="label">Alias URIs</label>
        <textarea
          id="external-aliases"
          v-model="aliasUrisText"
          rows="3"
          class="input"
          :aria-invalid="aliasUrisError ? 'true' : undefined"
          aria-describedby="aliasUrisError ? 'external-aliases-error' : undefined"
          @blur="onAliasBlur"
          @input="touched.aliasUris && validateField('aliasUris')"
        ></textarea>
        <div id="external-aliases-error" class="min-h-[1.25rem]">
          <p v-if="aliasUrisError" class="field-error">{{ aliasUrisError }}</p>
        </div>
      </div>

      <div class="mb-3">
        <label for="external-description" class="label">Description</label>
        <textarea
          id="external-description"
          v-model="description"
          rows="3"
          class="input"
          :aria-invalid="descriptionError ? 'true' : undefined"
          aria-describedby="descriptionError ? 'external-description-error' : undefined"
          @blur="onDescriptionBlur"
          @input="touched.description && validateField('description')"
        ></textarea>
        <div id="external-description-error" class="min-h-[1.25rem]">
          <p v-if="descriptionError" class="field-error">{{ descriptionError }}</p>
        </div>
      </div>

      <FileField
        v-model:file="file"
        :field-error="fileError"
        required
        @syntax-error="onSyntaxError"
      />

      <div class="mt-4 flex gap-2">
        <button type="submit" class="btn-primary" :disabled="submitting || Boolean(syntaxError)">
          {{ submitting ? 'Submitting…' : 'Submit' }}
        </button>
        <button type="button" class="btn" @click="cancel">Cancel</button>
      </div>
    </form>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import FileField from '../components/FileField.vue'
import ValidationReport from '../components/ValidationReport.vue'
import { ApiError, registerExternalVocabulary } from '../api'
import { isAdmin } from '../auth'
import { UNAUTHORIZED_MESSAGE, isForbidden, problemDetail } from '../errors'
import { setExternalFlash } from '../flash'
import type { ProblemIssue } from '../types'

const router = useRouter()
const admin = computed(() => isAdmin())

const name = ref('')
const namespaceUri = ref('')
const aliasUrisText = ref('')
const description = ref('')
const file = ref<File | null>(null)

const nameError = ref('')
const namespaceUriError = ref('')
const aliasUrisError = ref('')
const descriptionError = ref('')
const fileError = ref('')
const syntaxError = ref<string | null>(null)
const formError = ref('')
const validationIssues = ref<ProblemIssue[]>([])
const validationTruncated = ref(false)
const submitting = ref(false)

const touched = reactive({
  name: false,
  namespaceUri: false,
  aliasUris: false,
  description: false,
})
const formRef = ref<HTMLFormElement | null>(null)

function normalizedUri(value: string): string {
  return value.replace(/[#/]+$/, '')
}

function isAbsoluteUri(value: string): boolean {
  return /^[A-Za-z][A-Za-z0-9+.-]*:[^\s]+$/.test(value)
}

function aliasLines(): string[] {
  return aliasUrisText.value
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
}

function validateField(field: 'name' | 'namespaceUri' | 'aliasUris' | 'description'): void {
  if (field === 'name') {
    if (!name.value || name.value.length < 3 || name.value.length > 64) {
      nameError.value = 'Name is required and must be 3 to 64 characters.'
    } else if (!/^[A-Z][a-zA-Z0-9]*$/.test(name.value)) {
      nameError.value =
        'Name must start with an uppercase letter and contain only letters and numbers.'
    } else {
      nameError.value = ''
    }
  }
  if (field === 'namespaceUri') {
    if (!namespaceUri.value || !isAbsoluteUri(namespaceUri.value)) {
      namespaceUriError.value = 'Namespace URI is required and must be an absolute URI.'
    } else {
      namespaceUriError.value = ''
    }
  }
  if (field === 'description') {
    if (description.value.trim().length > 1000) {
      descriptionError.value = 'Description must be at most 1000 characters.'
    } else {
      descriptionError.value = ''
    }
  }
  if (field === 'aliasUris') {
    const lines = aliasLines()
    let error = ''
    if (lines.length > 20) {
      error = 'At most 20 alias URIs are allowed.'
    } else {
      const keys = new Set<string>()
      const namespaceKey = normalizedUri(namespaceUri.value)
      for (const line of lines) {
        if (!isAbsoluteUri(line)) {
          error = 'Each alias URI must be an absolute URI.'
          break
        }
        const key = normalizedUri(line)
        if (key === namespaceKey || keys.has(key)) {
          error = 'Alias URIs must be unique and different from the namespace URI.'
          break
        }
        keys.add(key)
      }
    }
    aliasUrisError.value = error
  }
}

function onNameBlur(): void {
  touched.name = true
  validateField('name')
}

function onNamespaceBlur(): void {
  touched.namespaceUri = true
  validateField('namespaceUri')
}

function onAliasBlur(): void {
  touched.aliasUris = true
  validateField('aliasUris')
}

function onDescriptionBlur(): void {
  touched.description = true
  validateField('description')
}

function validateAll(): boolean {
  validateField('name')
  validateField('namespaceUri')
  validateField('aliasUris')
  validateField('description')
  if (!file.value) fileError.value = 'Vocabulary file is required.'
  else fileError.value = ''
  return (
    !nameError.value &&
    !namespaceUriError.value &&
    !aliasUrisError.value &&
    !descriptionError.value &&
    !fileError.value
  )
}

async function focusFirstError(): Promise<void> {
  await nextTick()
  const target = formRef.value?.querySelector<HTMLElement>('[aria-invalid="true"]')
  target?.focus()
}

function onSyntaxError(message: string | null): void {
  syntaxError.value = message
  fileError.value = ''
}

async function onSubmit(): Promise<void> {
  validationIssues.value = []
  validationTruncated.value = false
  formError.value = ''
  if (!validateAll()) {
    await focusFirstError()
    return
  }
  if (!file.value || syntaxError.value) return
  submitting.value = true
  try {
    const response = await registerExternalVocabulary({
      name: name.value,
      namespaceUri: namespaceUri.value,
      aliasUris: aliasLines(),
      description: description.value.trim() || undefined,
      file: file.value,
    })
    setExternalFlash(`External vocabulary ${response.name} was registered.`)
    await router.push('/external-vocabularies')
  } catch (error) {
    if (isForbidden(error)) {
      formError.value = UNAUTHORIZED_MESSAGE
      return
    }
    if (error instanceof ApiError && error.status === 400) {
      if (error.issues && error.issues.length > 0) {
        validationIssues.value = error.issues
        validationTruncated.value = error.truncated
      } else {
        formError.value = error.detail
      }
      return
    }
    if (error instanceof ApiError && (error.status === 500 || error.status === 503)) {
      formError.value = `Something went wrong. Retry later or contact support.${error.detail ? ' ' + error.detail : ''}`
      return
    }
    formError.value = problemDetail(error)
  } finally {
    submitting.value = false
  }
}

function cancel(): void {
  void router.push('/external-vocabularies')
}
</script>
