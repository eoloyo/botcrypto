<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import Button from 'primevue/button';
import { ApiError, type ProblemIssue } from '@/api/client';
import { createExternalVocabulary } from '@/api/endpoints';
import { isAdmin } from '@/auth';
import FormField from '@/components/FormField.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import ValidationReport from '@/components/ValidationReport.vue';
import { setFlash } from '@/stores/flash';
import { FORBIDDEN_TEXT, GENERIC_ERROR_TEXT, withDetail } from '@/utils/errorTexts';
import { checkFileSize, checkTurtleSyntax, readFileText } from '@/utils/turtle';
import { validateAbsoluteUri, validateName, validateOptionalText } from '@/utils/validation';

// The registration form of an external vocabulary (route /external-vocabularies/new,
// D210). Rules of D30, D37, D56 and D73; the Turtle syntax check runs in the
// browser as D13. Registration checks Turtle syntax only (D30).

const MAX_ALIAS_URIS = 20;

const router = useRouter();

const name = ref('');
const namespaceUri = ref('');
const aliasUrisText = ref('');
const description = ref('');
const file = ref<File | null>(null);

const nameInput = ref<HTMLInputElement | null>(null);
const namespaceUriInput = ref<HTMLInputElement | null>(null);
const aliasUrisInput = ref<HTMLTextAreaElement | null>(null);
const fileInput = ref<HTMLInputElement | null>(null);

const fieldErrors = reactive({
  name: '',
  namespaceUri: '',
  aliasUris: '',
  description: '',
  file: '',
});
const fileCheck = reactive<{ status: 'none' | 'ok' | 'error'; message: string }>({
  status: 'none',
  message: '',
});
const reportIssues = ref<ProblemIssue[] | null>(null);
const serverError = ref('');
const submitting = ref(false);

const submitDisabled = computed(() => submitting.value || fileCheck.status === 'error');

const fileMessage = computed(() => fieldErrors.file || fileCheck.message);
const fileMessageKind = computed<'error' | 'ok' | 'info'>(() => {
  if (fieldErrors.file) return 'error';
  if (fileCheck.status === 'ok') return 'ok';
  if (fileCheck.status === 'error') return 'error';
  return 'info';
});

function aliasUris(): string[] {
  return aliasUrisText.value
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line.length > 0);
}

function validateAliasUris(): string {
  const uris = aliasUris();
  if (uris.length > MAX_ALIAS_URIS) return `At most ${MAX_ALIAS_URIS} alias URIs are allowed.`;
  for (const uri of uris) {
    const error = validateAbsoluteUri(uri, 'Alias URI');
    if (error) return 'Each alias URI must be an absolute URI.';
  }
  return '';
}

async function onFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement;
  const selected = input.files?.[0] ?? null;
  file.value = selected;
  fieldErrors.file = '';
  reportIssues.value = null;
  if (!selected) {
    fileCheck.status = 'none';
    fileCheck.message = '';
    return;
  }
  const sizeError = checkFileSize(selected.size);
  if (sizeError) {
    fileCheck.status = 'error';
    fileCheck.message = sizeError;
    return;
  }
  const content = await readFileText(selected);
  const syntax = checkTurtleSyntax(content);
  fileCheck.status = syntax.ok ? 'ok' : 'error';
  fileCheck.message = syntax.message;
}

function focusFirstError(): void {
  if (fieldErrors.name) nameInput.value?.focus();
  else if (fieldErrors.namespaceUri) namespaceUriInput.value?.focus();
  else if (fieldErrors.aliasUris) aliasUrisInput.value?.focus();
  else if (fieldErrors.file) fileInput.value?.focus();
}

async function onSubmit(): Promise<void> {
  fieldErrors.name = validateName(name.value) ?? '';
  fieldErrors.namespaceUri = validateAbsoluteUri(namespaceUri.value, 'Namespace URI') ?? '';
  fieldErrors.aliasUris = validateAliasUris();
  fieldErrors.description = validateOptionalText(description.value, 'Description') ?? '';
  fieldErrors.file = file.value ? '' : 'Vocabulary file is required.';
  if (
    fieldErrors.name ||
    fieldErrors.namespaceUri ||
    fieldErrors.aliasUris ||
    fieldErrors.description ||
    fieldErrors.file
  ) {
    focusFirstError();
    return;
  }
  if (fileCheck.status === 'error' || !file.value) return;
  submitting.value = true;
  serverError.value = '';
  reportIssues.value = null;
  const formData = new FormData();
  formData.append('name', name.value.trim());
  formData.append('namespaceUri', namespaceUri.value.trim());
  // D56: one multipart part 'aliasUris' per URI.
  for (const uri of aliasUris()) {
    formData.append('aliasUris', uri);
  }
  // D148: a description that is blank after trimming is treated as absent.
  if (description.value.trim()) {
    formData.append('description', description.value.trim());
  }
  formData.append('vocabularyFile', file.value, file.value.name);
  try {
    const created = await createExternalVocabulary(formData);
    setFlash(`External vocabulary ${created.name} was registered.`);
    await router.push('/external-vocabularies');
  } catch (error) {
    if (error instanceof ApiError) {
      if (error.status === 400 && error.issues.length > 0) {
        reportIssues.value = error.issues;
      } else if (error.status === 403) {
        serverError.value = FORBIDDEN_TEXT;
      } else if (error.status === 500 || error.status === 503) {
        serverError.value = withDetail(GENERIC_ERROR_TEXT, error.detail);
      } else {
        serverError.value = error.detail ?? GENERIC_ERROR_TEXT;
      }
    } else {
      serverError.value = GENERIC_ERROR_TEXT;
    }
  } finally {
    submitting.value = false;
  }
}

function onCancel(): void {
  void router.push('/external-vocabularies');
}
</script>

<template>
  <section class="max-w-2xl">
    <h1 class="mb-4 text-xl font-semibold">Register external vocabulary</h1>
    <ProblemAlert v-if="!isAdmin" :message="FORBIDDEN_TEXT" />
    <form v-else novalidate @submit.prevent="onSubmit">
      <ValidationReport v-if="reportIssues" :issues="reportIssues" />
      <ProblemAlert v-if="serverError" :message="serverError" />
      <FormField id="name" label="Name" :required="true" :message="fieldErrors.name">
        <input
          id="name"
          ref="nameInput"
          v-model="name"
          type="text"
          aria-required="true"
          :aria-invalid="fieldErrors.name ? 'true' : undefined"
          class="w-full rounded border border-gray-400 px-2 py-1"
        />
      </FormField>
      <FormField
        id="namespaceUri"
        label="Namespace URI"
        :required="true"
        :message="fieldErrors.namespaceUri"
      >
        <input
          id="namespaceUri"
          ref="namespaceUriInput"
          v-model="namespaceUri"
          type="text"
          aria-required="true"
          :aria-invalid="fieldErrors.namespaceUri ? 'true' : undefined"
          class="w-full rounded border border-gray-400 px-2 py-1"
        />
      </FormField>
      <FormField
        id="aliasUris"
        label="Alias URIs"
        :required="false"
        :message="fieldErrors.aliasUris"
        message-kind="error"
      >
        <textarea
          id="aliasUris"
          ref="aliasUrisInput"
          v-model="aliasUrisText"
          rows="3"
          :aria-invalid="fieldErrors.aliasUris ? 'true' : undefined"
          class="w-full rounded border border-gray-400 px-2 py-1"
          placeholder="One alias URI per line"
        ></textarea>
      </FormField>
      <FormField
        id="description"
        label="Description"
        :required="false"
        :message="fieldErrors.description"
      >
        <textarea
          id="description"
          v-model="description"
          rows="3"
          :aria-invalid="fieldErrors.description ? 'true' : undefined"
          class="w-full rounded border border-gray-400 px-2 py-1"
        ></textarea>
      </FormField>
      <FormField
        id="vocabularyFile"
        label="Vocabulary file"
        :required="true"
        :message="fileMessage"
        :message-kind="fileMessageKind"
      >
        <input
          id="vocabularyFile"
          ref="fileInput"
          type="file"
          accept=".ttl,text/turtle"
          aria-required="true"
          :aria-invalid="fileMessageKind === 'error' && fileMessage ? 'true' : undefined"
          class="w-full"
          @change="onFileChange"
        />
      </FormField>
      <div class="flex gap-2">
        <Button
          type="submit"
          label="Submit"
          :disabled="submitDisabled"
          class="rounded bg-blue-700 px-4 py-2 text-white hover:bg-blue-800 disabled:opacity-50"
        />
        <Button
          type="button"
          label="Cancel"
          class="rounded border border-gray-400 px-4 py-2 hover:bg-gray-100"
          @click="onCancel"
        />
      </div>
    </form>
  </section>
</template>
