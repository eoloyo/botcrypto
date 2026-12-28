<script setup lang="ts">
import { reactive, ref } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import Button from 'primevue/button';
import { ApiError, createExternalVocabulary } from '../api';
import { isAdmin } from '../auth';
import { setSuccessFlash } from '../flash';
import { mapProblem, UNAUTHORIZED_TEXT, type ProblemIssue, type ProblemView } from '../problems';
import {
  checkUploadFile,
  focusField,
  isAbsoluteUri,
  normalizeKey,
  validateOptionalText,
  validateVocabularyName,
} from '../forms';
import ProblemAlert from '../components/ProblemAlert.vue';
import ValidationReport from '../components/ValidationReport.vue';

const router = useRouter();

const name = ref('');
const namespaceUri = ref('');
const aliasText = ref('');
const description = ref('');
const file = ref<File | null>(null);
const errors = reactive({ name: '', namespaceUri: '', aliasUris: '', description: '', file: '' });
const syntaxMessage = ref('');
const fileBlocked = ref(false);
const reportIssues = ref<ProblemIssue[]>([]);
const reportTruncated = ref(false);
const alertView = ref<ProblemView | null>(null);

function aliasValues(): string[] {
  return aliasText.value
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0);
}

function chooseFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const selected = input.files && input.files.length > 0 ? input.files[0] : null;
  file.value = selected;
  errors.file = '';
  syntaxMessage.value = '';
  fileBlocked.value = false;
  if (!selected) {
    return;
  }
  const base = isAbsoluteUri(namespaceUri.value) ? namespaceUri.value.trim() : undefined;
  void checkUploadFile(selected, base).then((result) => {
    errors.file = result.fileError;
    syntaxMessage.value = result.syntax?.message ?? '';
    fileBlocked.value = result.blocked;
  });
}

function validateAliases(): string {
  const aliases = aliasValues();
  if (aliases.length > 20) {
    return 'At most 20 alias URIs are allowed.';
  }
  const namespaceKey = isAbsoluteUri(namespaceUri.value)
    ? normalizeKey(namespaceUri.value.trim())
    : '';
  const seen = new Set<string>();
  for (const alias of aliases) {
    if (!isAbsoluteUri(alias)) {
      return 'Each alias URI must be an absolute URI.';
    }
    const key = normalizeKey(alias);
    if (key === namespaceKey || seen.has(key)) {
      return 'Alias URIs must be unique and must differ from the namespace URI.';
    }
    seen.add(key);
  }
  return '';
}

function validateAll(): boolean {
  errors.name = validateVocabularyName(name.value);
  errors.namespaceUri = !namespaceUri.value.trim()
    ? 'Namespace URI is required.'
    : !isAbsoluteUri(namespaceUri.value)
      ? 'Namespace URI must be an absolute URI.'
      : '';
  errors.aliasUris = validateAliases();
  errors.description = validateOptionalText(description.value, 'Description');
  if (!file.value) {
    errors.file = 'Vocabulary file is required.';
  }
  if (errors.name) {
    focusField('external-name');
    return false;
  }
  if (errors.namespaceUri) {
    focusField('external-namespace');
    return false;
  }
  if (errors.aliasUris) {
    focusField('external-aliases');
    return false;
  }
  if (errors.description) {
    focusField('external-description');
    return false;
  }
  if (errors.file) {
    focusField('external-file');
    return false;
  }
  return true;
}

async function onSubmit() {
  reportIssues.value = [];
  reportTruncated.value = false;
  alertView.value = null;
  if (!validateAll() || fileBlocked.value || !file.value) {
    return;
  }
  const form = new FormData();
  form.append('name', name.value.trim());
  form.append('namespaceUri', namespaceUri.value.trim());
  for (const alias of aliasValues()) {
    form.append('aliasUris', alias);
  }
  if (description.value.trim()) {
    form.append('description', description.value.trim());
  }
  form.append('vocabularyFile', file.value);
  try {
    const created = await createExternalVocabulary(form);
    setSuccessFlash(
      '/external-vocabularies',
      `External vocabulary ${created.name} was registered.`,
    );
    await router.push('/external-vocabularies');
  } catch (error) {
    const problem = error instanceof ApiError ? error.problem : null;
    const view = mapProblem(problem, 'externalForm');
    if (view.kind === 'report') {
      reportIssues.value = view.issues ?? [];
      reportTruncated.value = view.truncated ?? false;
    } else if (view.kind === 'auth' || view.kind === 'login') {
      alertView.value = { kind: 'auth', text: UNAUTHORIZED_TEXT };
    } else {
      alertView.value = view;
    }
  }
}
</script>

<template>
  <div>
    <p class="mb-3">
      <RouterLink to="/external-vocabularies" class="underline"
        >Back to external vocabularies</RouterLink
      >
    </p>
    <h1 class="text-2xl font-bold mb-4">Register external vocabulary</h1>

    <div v-if="!isAdmin()" role="alert" class="alert">
      You are not authorized to perform this action.
    </div>

    <template v-else>
      <ValidationReport
        v-if="reportIssues.length > 0"
        :issues="reportIssues"
        :truncated="reportTruncated"
      />
      <ProblemAlert v-if="alertView" :view="alertView" />

      <form class="card max-w-2xl" novalidate @submit.prevent="onSubmit">
        <div class="mb-2">
          <label for="external-name" class="label"> Name <span aria-hidden="true">*</span> </label>
          <input
            id="external-name"
            v-model="name"
            class="input"
            type="text"
            aria-required="true"
            :aria-invalid="errors.name ? 'true' : undefined"
            @blur="errors.name = validateVocabularyName(name)"
          />
          <p class="error-text">{{ errors.name }}</p>
        </div>

        <div class="mb-2">
          <label for="external-namespace" class="label">
            Namespace URI <span aria-hidden="true">*</span>
          </label>
          <input
            id="external-namespace"
            v-model="namespaceUri"
            class="input"
            type="text"
            aria-required="true"
            :aria-invalid="errors.namespaceUri ? 'true' : undefined"
            @blur="
              errors.namespaceUri = !namespaceUri.trim()
                ? 'Namespace URI is required.'
                : !isAbsoluteUri(namespaceUri)
                  ? 'Namespace URI must be an absolute URI.'
                  : ''
            "
          />
          <p class="error-text">{{ errors.namespaceUri }}</p>
        </div>

        <div class="mb-2">
          <label for="external-aliases" class="label">Alias URIs</label>
          <textarea
            id="external-aliases"
            v-model="aliasText"
            class="input"
            rows="3"
            @blur="errors.aliasUris = validateAliases()"
          />
          <p class="error-text">{{ errors.aliasUris }}</p>
        </div>

        <div class="mb-2">
          <label for="external-description" class="label">Description</label>
          <textarea
            id="external-description"
            v-model="description"
            class="input"
            rows="3"
            @blur="errors.description = validateOptionalText(description, 'Description')"
          />
          <p class="error-text">{{ errors.description }}</p>
        </div>

        <div class="mb-2">
          <label for="external-file" class="label">
            Vocabulary file <span aria-hidden="true">*</span>
          </label>
          <input
            id="external-file"
            class="input"
            type="file"
            accept=".ttl,text/turtle"
            aria-required="true"
            :aria-invalid="errors.file ? 'true' : undefined"
            @change="chooseFile"
          />
          <p class="error-text">{{ errors.file }}</p>
          <p v-if="syntaxMessage" aria-live="polite" class="text-sm">{{ syntaxMessage }}</p>
        </div>

        <div class="flex gap-2 mt-4">
          <Button label="Submit" class="btn btn-primary" type="submit" :disabled="fileBlocked" />
          <Button
            label="Cancel"
            class="btn"
            type="button"
            @click="router.push('/external-vocabularies')"
          />
        </div>
      </form>
    </template>
  </div>
</template>
