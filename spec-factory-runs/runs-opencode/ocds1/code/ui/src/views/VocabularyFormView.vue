<template>
  <section aria-labelledby="vocab-form-heading">
    <div class="mb-4">
      <RouterLink to="/vocabularies" class="text-sm">Back to vocabulary list</RouterLink>
      <h1 id="vocab-form-heading" class="mt-2 text-2xl font-semibold text-slate-900">
        {{ mode === 'create' ? 'Create vocabulary' : `New version of ${vocabName}` }}
      </h1>
    </div>

    <div v-if="!admin" role="alert" class="alert">
      You are not authorized to perform this action.
    </div>

    <template v-else>
      <div v-if="loadingInitial" class="card">Loading vocabulary…</div>
      <div v-else-if="initialError" role="alert" class="alert">
        {{ initialError }}
        <div class="mt-2">
          <RouterLink to="/vocabularies">Back to vocabulary list</RouterLink>
        </div>
      </div>
      <form v-else ref="formRef" class="card" novalidate @submit.prevent="onSubmit">
        <p v-if="mode === 'version' && latestVersion !== null" class="mb-4 text-sm text-slate-700">
          Submitting creates version {{ latestVersion + 1 }} and deprecates every older ACTIVE
          version.
        </p>

        <ValidationReport
          v-if="validationIssues.length > 0"
          :issues="validationIssues"
          :truncated="validationTruncated"
        />
        <div v-if="formError" role="alert" class="alert mb-4">{{ formError }}</div>

        <div v-if="mode === 'create'" class="mb-3">
          <div class="label">
            <label for="vocab-name">Name</label> <span aria-hidden="true">*</span>
          </div>
          <input
            id="vocab-name"
            ref="nameInput"
            v-model="name"
            type="text"
            class="input"
            aria-required="true"
            :aria-invalid="nameError ? 'true' : undefined"
            aria-describedby="nameError ? 'vocab-name-error' : undefined"
            maxlength="80"
            @blur="onNameBlur"
            @input="touched.name && validateField('name')"
          />
          <div id="vocab-name-error" class="min-h-[1.25rem]">
            <p v-if="nameError" class="field-error">{{ nameError }}</p>
          </div>
        </div>

        <div class="mb-3">
          <div class="label">
            <label for="vocab-description">Description</label> <span aria-hidden="true">*</span>
          </div>
          <textarea
            id="vocab-description"
            ref="descriptionInput"
            v-model="description"
            rows="4"
            class="input"
            aria-required="true"
            :aria-invalid="descriptionError ? 'true' : undefined"
            aria-describedby="descriptionError ? 'vocab-description-error' : undefined"
            @blur="onDescriptionBlur"
            @input="touched.description && validateField('description')"
          ></textarea>
          <div id="vocab-description-error" class="min-h-[1.25rem]">
            <p v-if="descriptionError" class="field-error">{{ descriptionError }}</p>
          </div>
        </div>

        <div v-if="mode === 'version'" class="mb-3">
          <div class="label">
            <label for="vocab-changelog">Change log</label> <span aria-hidden="true">*</span>
          </div>
          <textarea
            id="vocab-changelog"
            ref="changelogInput"
            v-model="changelog"
            rows="3"
            class="input"
            aria-required="true"
            :aria-invalid="changelogError ? 'true' : undefined"
            aria-describedby="changelogError ? 'vocab-changelog-error' : undefined"
            @blur="onChangelogBlur"
            @input="touched.changelog && validateField('changelog')"
          ></textarea>
          <div id="vocab-changelog-error" class="min-h-[1.25rem]">
            <p v-if="changelogError" class="field-error">{{ changelogError }}</p>
          </div>
        </div>

        <FileField
          v-model:file="file"
          :field-error="fileError"
          :initial-label="currentLabel"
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
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import FileField from '../components/FileField.vue'
import ValidationReport from '../components/ValidationReport.vue'
import { ApiError } from '../api'
import {
  createVocabulary,
  createVocabularyVersion,
  getVocabulary,
  getVocabularyContent,
} from '../api'
import { isAdmin } from '../auth'
import { UNAUTHORIZED_MESSAGE, isForbidden, problemDetail } from '../errors'
import { setFlash } from '../flash'
import type { ProblemIssue } from '../types'

const props = defineProps<{
  mode: 'create' | 'version'
  vocabularyName?: string
}>()

const router = useRouter()
const admin = computed(() => isAdmin())
const vocabName = computed(() => props.vocabularyName ?? '')

const name = ref('')
const description = ref('')
const changelog = ref('')
const file = ref<File | null>(null)
const currentLabel = ref('')
const latestVersion = ref<number | null>(null)

const nameError = ref('')
const descriptionError = ref('')
const changelogError = ref('')
const fileError = ref('')
const syntaxError = ref<string | null>(null)
const formError = ref('')
const validationIssues = ref<ProblemIssue[]>([])
const validationTruncated = ref(false)
const submitting = ref(false)
const loadingInitial = ref(false)
const initialError = ref('')

const touched = reactive({ name: false, description: false, changelog: false, file: false })
const formRef = ref<HTMLFormElement | null>(null)
const nameInput = ref<HTMLInputElement | null>(null)
const descriptionInput = ref<HTMLTextAreaElement | null>(null)
const changelogInput = ref<HTMLTextAreaElement | null>(null)

function validateField(field: 'name' | 'description' | 'changelog'): void {
  if (field === 'name' && props.mode === 'create') {
    if (!name.value || name.value.length < 3 || name.value.length > 64) {
      nameError.value = 'Name is required and must be 3 to 64 characters.'
    } else if (!/^[A-Z][a-zA-Z0-9]*$/.test(name.value)) {
      nameError.value =
        'Name must start with an uppercase letter and contain only letters and numbers.'
    } else {
      nameError.value = ''
    }
  }
  if (field === 'description') {
    const length = description.value.trim().length
    if (length < 1 || length > 1000) {
      descriptionError.value = 'Description is required and must be at most 1000 characters.'
    } else {
      descriptionError.value = ''
    }
  }
  if (field === 'changelog' && props.mode === 'version') {
    const length = changelog.value.trim().length
    if (length < 1 || length > 1000) {
      changelogError.value = 'Change log is required and must be at most 1000 characters.'
    } else {
      changelogError.value = ''
    }
  }
}

function onNameBlur(): void {
  touched.name = true
  validateField('name')
}

function onDescriptionBlur(): void {
  touched.description = true
  validateField('description')
}

function onChangelogBlur(): void {
  touched.changelog = true
  validateField('changelog')
}

function validateAll(): boolean {
  if (props.mode === 'create') validateField('name')
  validateField('description')
  if (props.mode === 'version') validateField('changelog')
  if (!file.value) fileError.value = 'Vocabulary file is required.'
  else fileError.value = ''
  return !nameError.value && !descriptionError.value && !changelogError.value && !fileError.value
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
    const response =
      props.mode === 'create'
        ? await createVocabulary({
            name: name.value,
            description: description.value.trim(),
            file: file.value,
          })
        : await createVocabularyVersion(vocabName.value, {
            description: description.value.trim(),
            changelog: changelog.value.trim(),
            file: file.value,
          })
    setFlash({
      successMessage: `Version ${response.version} of ${response.name} was created.`,
      warnings: response.validationWarnings ?? [],
      vocabularyName: response.name,
    })
    await router.push(
      `/vocabularies/${encodeURIComponent(response.name)}/versions/${response.version}`,
    )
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
  if (props.mode === 'create') void router.push('/vocabularies')
  else void router.push(`/vocabularies/${encodeURIComponent(vocabName.value)}`)
}

async function loadInitial(): Promise<void> {
  if (!admin.value) return
  if (props.mode !== 'version') return
  loadingInitial.value = true
  initialError.value = ''
  try {
    const [vocab, content] = await Promise.all([
      getVocabulary(vocabName.value),
      getVocabularyContent(vocabName.value),
    ])
    latestVersion.value = vocab.version
    description.value = vocab.description
    const currentFile = new File([content], `${vocab.name}.ttl`, { type: 'text/turtle' })
    currentLabel.value = `${vocab.name}.ttl (current content)`
    file.value = currentFile
  } catch (error) {
    if (isForbidden(error)) {
      initialError.value = UNAUTHORIZED_MESSAGE
    } else if (error instanceof ApiError && error.status === 404) {
      initialError.value = 'Vocabulary not found.'
    } else if (error instanceof ApiError && (error.status === 500 || error.status === 503)) {
      initialError.value = `Something went wrong. Retry later or contact support.${error.detail ? ' ' + error.detail : ''}`
    } else {
      initialError.value = problemDetail(error)
    }
  } finally {
    loadingInitial.value = false
  }
}

watch(
  () => props.mode,
  () => {
    if (props.mode === 'create') {
      name.value = ''
      description.value = ''
      changelog.value = ''
      file.value = null
      currentLabel.value = ''
      latestVersion.value = null
    }
  },
)

onMounted(() => void loadInitial())
</script>
