<template>
  <div class="mb-3">
    <div class="label">
      <label :for="inputId">Vocabulary file</label>
      <span v-if="required" aria-hidden="true">*</span>
    </div>
    <input
      :id="inputId"
      type="file"
      class="block w-full text-sm text-slate-700"
      :aria-required="required ? 'true' : undefined"
      :aria-invalid="hasError ? 'true' : undefined"
      :aria-describedby="inputId + '-message'"
      @change="onChange"
    />
    <div :id="inputId + '-message'" class="min-h-[1.25rem] text-sm">
      <p v-if="fieldError" class="field-error">{{ fieldError }}</p>
      <p v-else-if="localError" class="field-error" role="alert">{{ localError }}</p>
      <p v-else-if="syntaxMessage" class="text-green-800">{{ syntaxMessage }}</p>
      <p v-else-if="displayName" class="text-slate-600">{{ displayName }}</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Parser } from 'n3'
import { computed, ref, useId, watch } from 'vue'

const MAX_FILE_BYTES = 5 * 1024 * 1024

const props = defineProps<{
  file: File | null
  fieldError?: string | null
  required?: boolean
  initialLabel?: string
}>()

const emit = defineEmits<{
  (event: 'update:file', value: File | null): void
  (event: 'syntax-error', value: string | null): void
}>()

const inputId = useId()
const localError = ref('')
const syntaxMessage = ref('')
const displayName = ref('')
let parseNonce = 0

const hasError = computed(() => Boolean(props.fieldError || localError.value))

function onChange(event: Event): void {
  const target = event.target as HTMLInputElement
  const selected = target.files && target.files.length > 0 ? target.files[0] : null
  displayName.value = ''
  emit('update:file', selected)
}

function parseFile(file: File): void {
  const nonce = ++parseNonce
  localError.value = ''
  syntaxMessage.value = ''
  if (file.size > MAX_FILE_BYTES) {
    localError.value = 'The file is larger than 5 MB.'
    emit('syntax-error', 'The file is larger than 5 MB.')
    return
  }
  file
    .text()
    .then((text) => {
      if (nonce !== parseNonce) return
      try {
        new Parser().parse(text)
        syntaxMessage.value = 'Syntax check passed.'
        emit('syntax-error', null)
      } catch (error: unknown) {
        const raw = error as { message?: string; context?: { line?: number; column?: number } }
        const message = raw?.message ?? ''
        const lineMatch = message.match(/line\s+(\d+)/i)
        const columnMatch = message.match(/column\s+(\d+)/i)
        const line = lineMatch ? lineMatch[1] : String(raw?.context?.line ?? 1)
        const column = columnMatch ? columnMatch[1] : raw?.context?.column
        const location = column ? `line ${line}, column ${column}` : `line ${line}`
        const errorText = `Turtle syntax error on ${location}. ${message}`.trim()
        localError.value = errorText
        emit('syntax-error', errorText)
      }
    })
    .catch(() => {
      if (nonce !== parseNonce) return
      localError.value = 'The file could not be read.'
      emit('syntax-error', 'The file could not be read.')
    })
}

watch(
  () => props.file,
  (file) => {
    displayName.value = file ? props.initialLabel || file.name : ''
    if (!file) {
      parseNonce++
      localError.value = ''
      syntaxMessage.value = ''
      emit('syntax-error', null)
      return
    }
    parseFile(file)
  },
  { immediate: true },
)

watch(
  () => props.initialLabel,
  (value) => {
    if (props.file && value) displayName.value = value
  },
)
</script>
