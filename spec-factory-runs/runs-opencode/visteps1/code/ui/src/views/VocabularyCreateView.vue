<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import Button from 'primevue/button';
import { ApiError, type ProblemIssue } from '@/api/client';
import { createVocabulary } from '@/api/endpoints';
import { isAdmin } from '@/auth';
import FormField from '@/components/FormField.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import ValidationReport from '@/components/ValidationReport.vue';
import { setFlash } from '@/stores/flash';
import { FORBIDDEN_TEXT, GENERIC_ERROR_TEXT, withDetail } from '@/utils/errorTexts';
import { checkFileSize, checkTurtleSyntax, readFileText } from '@/utils/turtle';
import { validateName, validateRequiredText } from '@/utils/validation';

// The create form (route /vocabularies/new, D74). The creation form has no change
// log field; the UI sends changelog 'Initial version.' (D32).

const router = useRouter();

const name = ref('');
const description = ref('');
const file = ref<File | null>(null);

const nameInput = ref<HTMLInputElement | null>(null);
const descriptionInput = ref<HTMLTextAreaElement | null>(null);
const fileInput = ref<HTMLInputElement | null>(null);

const fieldErrors = reactive({ name: '', description: '', file: '' });
const fileCheck = reactive<{ status: 'none' | 'ok' | 'error'; message: string }>({
  status: 'none',
  message: '',
});
const reportIssues = ref<ProblemIssue[] | null>(null);
const serverError = ref('');
const submitting = ref(false);

// D62, D76: Submit is disabled only while the upload check shows a syntax error or
// a refused file. Field errors do not disable it.
const submitDisabled = computed(() => submitting.value || fileCheck.status === 'error');

const fileMessage = computed(() => fieldErrors.file || fileCheck.message);
const fileMessageKind = computed<'error' | 'ok' | 'info'>(() => {
  if (fieldErrors.file) return 'error';
  if (fileCheck.status === 'ok') return 'ok';
  if (fileCheck.status === 'error') return 'error';
  return 'info';
});

function validateField(field: 'name' | 'description'): void {
  if (field === 'name') {
    fieldErrors.name = validateName(name.value) ?? '';
  } else {
    fieldErrors.description = validateRequiredText(description.value, 'Description') ?? '';
  }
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
  else if (fieldErrors.description) descriptionInput.value?.focus();
  else if (fieldErrors.file) fileInput.value?.focus();
}

async function onSubmit(): Promise<void> {
  // D101: a click on Submit checks every field, touched or not, shows every error
  // under its field, sends nothing and moves the focus to the first field with an
  // error.
  fieldErrors.name = validateName(name.value) ?? '';
  fieldErrors.description = validateRequiredText(description.value, 'Description') ?? '';
  fieldErrors.file = file.value ? '' : 'Vocabulary file is required.';
  if (fieldErrors.name || fieldErrors.description || fieldErrors.file) {
    focusFirstError();
    return;
  }
  if (fileCheck.status === 'error' || !file.value) return;
  submitting.value = true;
  serverError.value = '';
  reportIssues.value = null;
  const formData = new FormData();
  formData.append('name', name.value.trim());
  formData.append('description', description.value.trim());
  formData.append('changelog', 'Initial version.');
  formData.append('vocabularyFile', file.value, file.value.name);
  try {
    const created = await createVocabulary(formData);
    // D14, D72: the details page of the new vocabulary opens and shows the
    // notification and the warnings there.
    setFlash(
      `Version ${created.version} of ${created.name} was created.`,
      created.validationWarnings ?? [],
    );
    await router.push(`/vocabularies/${encodeURIComponent(created.name)}`);
  } catch (error) {
    if (error instanceof ApiError) {
      if (error.status === 400 && error.issues.length > 0) {
        // D14: the validation report lists every issue above the form; the form
        // stays open.
        reportIssues.value = error.issues;
      } else if (error.status === 403) {
        serverError.value = FORBIDDEN_TEXT;
      } else if (error.status === 500 || error.status === 503) {
        serverError.value = withDetail(GENERIC_ERROR_TEXT, error.detail);
      } else {
        // 409, 413 and other answers show the problem detail as the API sends it
        // (D161); the form stays open with the values entered.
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
  void router.push('/vocabularies');
}
</script>

<template>
  <section class="max-w-2xl">
    <h1 class="mb-4 text-xl font-semibold">New vocabulary</h1>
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
          @blur="validateField('name')"
        />
      </FormField>
      <FormField
        id="description"
        label="Description"
        :required="true"
        :message="fieldErrors.description"
      >
        <textarea
          id="description"
          ref="descriptionInput"
          v-model="description"
          rows="4"
          aria-required="true"
          :aria-invalid="fieldErrors.description ? 'true' : undefined"
          class="w-full rounded border border-gray-400 px-2 py-1"
          @blur="validateField('description')"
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
