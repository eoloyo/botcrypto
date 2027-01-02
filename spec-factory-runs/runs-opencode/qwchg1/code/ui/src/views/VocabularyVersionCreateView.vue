<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Button from 'primevue/button';
import { ApiError, type ProblemIssue } from '@/api/client';
import { createVocabularyVersion, getVocabulary, getVocabularyContentText } from '@/api/endpoints';
import type { Vocabulary } from '@/api/types';
import { isAdmin } from '@/auth';
import FormField from '@/components/FormField.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import ValidationReport from '@/components/ValidationReport.vue';
import { setFlash } from '@/stores/flash';
import {
  FORBIDDEN_TEXT,
  GENERIC_ERROR_TEXT,
  REACTIVATION_WARNING_TEXT,
  VOCABULARY_NOT_FOUND_TEXT,
  errorMessage,
  withDetail,
} from '@/utils/errorTexts';
import { checkFileSize, checkTurtleSyntax, readFileText } from '@/utils/turtle';
import { isValidVocabularyName, validateRequiredText } from '@/utils/validation';

// The new version form (route /vocabularies/<Name>/versions/new, D74). Pre-filled
// with the latest version's description and with the latest version's content
// attached as the file, shown as '<Name>.ttl (current content)' (D33).

const route = useRoute();
const router = useRouter();

const vocabularyName = computed(() => String(route.params.name ?? ''));

const vocabulary = ref<Vocabulary | null>(null);
const loadError = ref('');
const notFound = ref(false);

const description = ref('');
const changelog = ref('');
const replacementFile = ref<File | null>(null);

const descriptionInput = ref<HTMLTextAreaElement | null>(null);
const changelogInput = ref<HTMLInputElement | null>(null);
const fileInput = ref<HTMLInputElement | null>(null);

const fieldErrors = reactive({ description: '', changelog: '', file: '' });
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

// D46: the fixed line of the new version form.
const fixedLine = computed(() => {
  if (!vocabulary.value) return '';
  const next = vocabulary.value.version + 1;
  return `Submitting creates version ${next} and deprecates every older ACTIVE version.`;
});

// D213: the new version form of a DEPRECATED vocabulary warns before submission.
const deprecatedLine = computed(() =>
  vocabulary.value?.status === 'DEPRECATED' ? REACTIVATION_WARNING_TEXT : '',
);

const currentContentLabel = computed(() => `${vocabularyName.value}.ttl (current content)`);

onMounted(async () => {
  // D49: an invalid path name is rejected by the API with 400. The UI knows the
  // name rules (D37), so it shows the not-found text without sending a request.
  if (!isValidVocabularyName(vocabularyName.value)) {
    notFound.value = true;
    return;
  }
  try {
    const found = await getVocabulary(vocabularyName.value);
    vocabulary.value = found;
    description.value = found.description;
    // D33, D13: the latest version's content is attached as the file, so the
    // browser syntax check runs on it and shows its result under the field.
    try {
      const content = await getVocabularyContentText(vocabularyName.value);
      const syntax = checkTurtleSyntax(content);
      fileCheck.status = syntax.ok ? 'ok' : 'error';
      fileCheck.message = syntax.message;
    } catch {
      // The content could not be fetched here; the submit path reports it (D33).
    }
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      notFound.value = true;
    } else {
      loadError.value = errorMessage(error, 'The vocabulary could not be loaded.');
    }
  }
});

async function onFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement;
  const selected = input.files?.[0] ?? null;
  replacementFile.value = selected;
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
  if (fieldErrors.description) descriptionInput.value?.focus();
  else if (fieldErrors.changelog) changelogInput.value?.focus();
  else if (fieldErrors.file) fileInput.value?.focus();
}

async function onSubmit(): Promise<void> {
  fieldErrors.description = validateRequiredText(description.value, 'Description') ?? '';
  fieldErrors.changelog = validateRequiredText(changelog.value, 'Change log') ?? '';
  if (fieldErrors.description || fieldErrors.changelog) {
    focusFirstError();
    return;
  }
  if (fileCheck.status === 'error') return;
  submitting.value = true;
  serverError.value = '';
  reportIssues.value = null;
  try {
    const formData = new FormData();
    formData.append('description', description.value.trim());
    formData.append('changelog', changelog.value.trim());
    // D33: the UI always sends a file, the new one or the current content fetched
    // from GET /content/<Name>. A description-only change creates a new version.
    let fileToSend = replacementFile.value;
    if (!fileToSend) {
      const content = await getVocabularyContentText(vocabularyName.value);
      fileToSend = new File([content], `${vocabularyName.value}.ttl`, { type: 'text/turtle' });
    }
    formData.append('vocabularyFile', fileToSend, fileToSend.name);
    const created = await createVocabularyVersion(vocabularyName.value, formData);
    // D113, D180: the details page opens with the new version selected and shows
    // the notification and the warnings there.
    setFlash(
      `Version ${created.version} of ${created.name} was created.`,
      created.validationWarnings ?? [],
    );
    await router.push(
      `/vocabularies/${encodeURIComponent(created.name)}/versions/${created.version}`,
    );
  } catch (error) {
    if (error instanceof ApiError) {
      if (error.status === 400 && error.issues.length > 0) {
        reportIssues.value = error.issues;
      } else if (error.status === 403) {
        serverError.value = FORBIDDEN_TEXT;
      } else if (error.status === 500 || error.status === 503) {
        serverError.value = withDetail(GENERIC_ERROR_TEXT, error.detail);
      } else {
        // 409 (for example the identical-version conflict of D46), 413 and other
        // answers show the problem detail as the API sends it (D161).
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
  void router.push(`/vocabularies/${encodeURIComponent(vocabularyName.value)}`);
}
</script>

<template>
  <section class="max-w-2xl">
    <h1 class="mb-4 text-xl font-semibold">New version of {{ vocabularyName }}</h1>
    <ProblemAlert v-if="!isAdmin" :message="FORBIDDEN_TEXT" />
    <ProblemAlert v-else-if="notFound" :message="VOCABULARY_NOT_FOUND_TEXT" />
    <ProblemAlert v-else-if="loadError" :message="loadError" />
    <form v-else novalidate @submit.prevent="onSubmit">
      <p
        v-if="deprecatedLine"
        role="status"
        class="mb-4 rounded border border-yellow-300 bg-yellow-50 p-3 text-sm text-yellow-800"
      >
        {{ deprecatedLine }}
      </p>
      <p v-if="fixedLine" class="mb-4 rounded bg-gray-100 p-3 text-sm text-gray-700">
        {{ fixedLine }}
      </p>
      <ValidationReport v-if="reportIssues" :issues="reportIssues" />
      <ProblemAlert v-if="serverError" :message="serverError" />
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
        ></textarea>
      </FormField>
      <FormField
        id="changelog"
        label="Change log"
        :required="true"
        :message="fieldErrors.changelog"
      >
        <input
          id="changelog"
          ref="changelogInput"
          v-model="changelog"
          type="text"
          aria-required="true"
          :aria-invalid="fieldErrors.changelog ? 'true' : undefined"
          class="w-full rounded border border-gray-400 px-2 py-1"
        />
      </FormField>
      <FormField
        id="vocabularyFile"
        label="Vocabulary file"
        :required="true"
        :message="fileMessage"
        :message-kind="fileMessageKind"
      >
        <p v-if="!replacementFile" class="mb-1 text-sm text-gray-600">
          {{ currentContentLabel }}
        </p>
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
