<script setup lang="ts">
import { reactive, ref } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import Button from 'primevue/button';
import { ApiError, createVocabulary } from '../api';
import { isAdmin } from '../auth';
import { setCreatedFlash } from '../flash';
import { mapProblem, UNAUTHORIZED_TEXT, type ProblemIssue, type ProblemView } from '../problems';
import {
  checkUploadFile,
  focusField,
  validateRequiredText,
  validateVocabularyName,
} from '../forms';
import ProblemAlert from '../components/ProblemAlert.vue';
import ValidationReport from '../components/ValidationReport.vue';

const router = useRouter();

const name = ref('');
const description = ref('');
const file = ref<File | null>(null);
const errors = reactive({ name: '', description: '', file: '' });
const syntaxMessage = ref('');
const fileBlocked = ref(false);
const reportIssues = ref<ProblemIssue[]>([]);
const reportTruncated = ref(false);
const alertView = ref<ProblemView | null>(null);

const initialChangelog = 'Initial version.';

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
  void checkUploadFile(selected).then((result) => {
    errors.file = result.fileError;
    syntaxMessage.value = result.syntax?.message ?? '';
    fileBlocked.value = result.blocked;
  });
}

function validateAll(): boolean {
  errors.name = validateVocabularyName(name.value);
  errors.description = validateRequiredText(description.value, 'Description');
  if (!file.value) {
    errors.file = 'Vocabulary file is required.';
  } else if (!errors.file) {
    errors.file = '';
  }
  if (errors.name) {
    focusField('vocabulary-name');
    return false;
  }
  if (errors.description) {
    focusField('vocabulary-description');
    return false;
  }
  if (errors.file) {
    focusField('vocabulary-file');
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
  form.append('description', description.value.trim());
  form.append('changelog', initialChangelog);
  form.append('vocabularyFile', file.value);
  try {
    const created = await createVocabulary(form);
    setCreatedFlash(
      `/vocabularies/${created.name}`,
      created.name,
      created.version,
      created.validationWarnings ?? [],
    );
    await router.push(`/vocabularies/${encodeURIComponent(created.name)}`);
  } catch (error) {
    const problem = error instanceof ApiError ? error.problem : null;
    const view = mapProblem(problem, 'form');
    if (view.kind === 'report') {
      reportIssues.value = view.issues ?? [];
      reportTruncated.value = view.truncated ?? false;
    } else if (view.kind === 'auth') {
      alertView.value = { kind: 'auth', text: UNAUTHORIZED_TEXT };
    } else if (view.kind === 'login') {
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
      <RouterLink to="/vocabularies" class="underline">Back to vocabulary list</RouterLink>
    </p>
    <h1 class="text-2xl font-bold mb-4">New vocabulary</h1>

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
          <label for="vocabulary-name" class="label">
            Name <span aria-hidden="true">*</span>
          </label>
          <input
            id="vocabulary-name"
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
          <label for="vocabulary-description" class="label">
            Description <span aria-hidden="true">*</span>
          </label>
          <textarea
            id="vocabulary-description"
            v-model="description"
            class="input"
            rows="3"
            aria-required="true"
            :aria-invalid="errors.description ? 'true' : undefined"
            @blur="errors.description = validateRequiredText(description, 'Description')"
          />
          <p class="error-text">{{ errors.description }}</p>
        </div>

        <div class="mb-2">
          <label for="vocabulary-file" class="label">
            Vocabulary file <span aria-hidden="true">*</span>
          </label>
          <input
            id="vocabulary-file"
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
          <Button label="Cancel" class="btn" type="button" @click="router.push('/vocabularies')" />
        </div>
      </form>
    </template>
  </div>
</template>
