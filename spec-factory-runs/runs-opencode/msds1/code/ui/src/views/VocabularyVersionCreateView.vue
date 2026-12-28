<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import Button from 'primevue/button';
import {
  ApiError,
  createVersion,
  downloadVocabularyContent,
  getVersion,
  getVocabulary,
  type Vocabulary,
  type VocabularyVersion,
} from '../api';
import { isAdmin } from '../auth';
import { setCreatedFlash } from '../flash';
import { mapProblem, UNAUTHORIZED_TEXT, type ProblemIssue, type ProblemView } from '../problems';
import { checkTurtle } from '../turtle';
import { checkUploadFile, focusField, validateRequiredText } from '../forms';
import ProblemAlert from '../components/ProblemAlert.vue';
import ValidationReport from '../components/ValidationReport.vue';

const route = useRoute();
const router = useRouter();

const name = computed(() => String(route.params.name ?? ''));
const vocabulary = ref<Vocabulary | null>(null);
const latest = ref<VocabularyVersion | null>(null);
const currentFile = ref<File | null>(null);
const selectedNewFile = ref<File | null>(null);
const description = ref('');
const changelog = ref('');
const notFound = ref(false);
const loadProblem = ref<ProblemView | null>(null);
const errors = reactive({ description: '', changelog: '', file: '' });
const syntaxMessage = ref('');
const fileBlocked = ref(false);
const reportIssues = ref<ProblemIssue[]>([]);
const reportTruncated = ref(false);
const alertView = ref<ProblemView | null>(null);

const fileNameDisplay = computed(() => {
  if (selectedNewFile.value) {
    return selectedNewFile.value.name;
  }
  if (currentFile.value) {
    return `${name.value}.ttl (current content)`;
  }
  return '';
});

const nextVersionLine = computed(() => {
  if (!vocabulary.value) {
    return '';
  }
  return `Submitting creates version ${vocabulary.value.version + 1} and deprecates every older ACTIVE version.`;
});

async function load() {
  notFound.value = false;
  loadProblem.value = null;
  try {
    vocabulary.value = await getVocabulary(name.value);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      notFound.value = true;
    } else {
      loadProblem.value =
        error instanceof ApiError
          ? mapProblem(error.problem, 'details')
          : mapProblem(null, 'details');
    }
    return;
  }
  try {
    latest.value = await getVersion(name.value, vocabulary.value.version);
    description.value = latest.value.description;
    const blob = await downloadVocabularyContent(name.value);
    const file = new File([blob], `${name.value}.ttl`, { type: 'text/turtle' });
    currentFile.value = file;
    const text = await file.text().catch(() => '');
    const syntax = checkTurtle(
      text,
      `${window.location.origin}/dummy/content/${name.value}/versions/${vocabulary.value.version + 1}`,
    );
    syntaxMessage.value = syntax.ok ? 'Syntax check passed.' : '';
  } catch (error) {
    loadProblem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'details')
        : mapProblem(null, 'details');
  }
}

function chooseFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const selected = input.files && input.files.length > 0 ? input.files[0] : null;
  selectedNewFile.value = selected;
  errors.file = '';
  fileBlocked.value = false;
  if (!selected) {
    syntaxMessage.value = currentFile.value ? 'Syntax check passed.' : '';
    return;
  }
  void checkUploadFile(selected).then((result) => {
    errors.file = result.fileError;
    syntaxMessage.value = result.syntax?.message ?? '';
    fileBlocked.value = result.blocked;
  });
}

function validateAll(): boolean {
  errors.description = validateRequiredText(description.value, 'Description');
  errors.changelog = validateRequiredText(changelog.value, 'Change log');
  if (!selectedNewFile.value && !currentFile.value) {
    errors.file = 'Vocabulary file is required.';
  }
  if (errors.description) {
    focusField('version-description');
    return false;
  }
  if (errors.changelog) {
    focusField('version-changelog');
    return false;
  }
  if (errors.file) {
    focusField('version-file');
    return false;
  }
  return true;
}

async function onSubmit() {
  reportIssues.value = [];
  reportTruncated.value = false;
  alertView.value = null;
  if (!validateAll() || fileBlocked.value) {
    return;
  }
  const upload = selectedNewFile.value ?? currentFile.value;
  if (!upload) {
    return;
  }
  const form = new FormData();
  form.append('description', description.value.trim());
  form.append('changelog', changelog.value.trim());
  form.append('vocabularyFile', upload);
  try {
    const created = await createVersion(name.value, form);
    setCreatedFlash(
      `/vocabularies/${name.value}/versions/${created.version}`,
      name.value,
      created.version,
      created.validationWarnings ?? [],
    );
    await router.push(
      `/vocabularies/${encodeURIComponent(name.value)}/versions/${created.version}`,
    );
  } catch (error) {
    const problem = error instanceof ApiError ? error.problem : null;
    const view = mapProblem(problem, 'form');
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

onMounted(() => {
  void load();
});
</script>

<template>
  <div>
    <p class="mb-3">
      <RouterLink :to="`/vocabularies/${encodeURIComponent(name)}`" class="underline">
        Back to vocabulary details
      </RouterLink>
    </p>
    <h1 class="text-2xl font-bold mb-4">New version of {{ name }}</h1>

    <div v-if="!isAdmin()" role="alert" class="alert">
      You are not authorized to perform this action.
    </div>

    <div v-else-if="notFound" role="alert" class="alert">Vocabulary not found.</div>

    <template v-else>
      <ProblemAlert v-if="loadProblem" :view="loadProblem" />
      <ValidationReport
        v-if="reportIssues.length > 0"
        :issues="reportIssues"
        :truncated="reportTruncated"
      />
      <ProblemAlert v-if="alertView" :view="alertView" />

      <form
        v-if="vocabulary && latest"
        class="card max-w-2xl"
        novalidate
        @submit.prevent="onSubmit"
      >
        <p class="mb-4 text-sm">{{ nextVersionLine }}</p>

        <div class="mb-2">
          <label for="version-description" class="label">
            Description <span aria-hidden="true">*</span>
          </label>
          <textarea
            id="version-description"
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
          <label for="version-changelog" class="label">
            Change log <span aria-hidden="true">*</span>
          </label>
          <textarea
            id="version-changelog"
            v-model="changelog"
            class="input"
            rows="3"
            aria-required="true"
            :aria-invalid="errors.changelog ? 'true' : undefined"
            @blur="errors.changelog = validateRequiredText(changelog, 'Change log')"
          />
          <p class="error-text">{{ errors.changelog }}</p>
        </div>

        <div class="mb-2">
          <label for="version-file" class="label">
            Vocabulary file <span aria-hidden="true">*</span>
          </label>
          <p class="text-sm mb-1">{{ fileNameDisplay }}</p>
          <input
            id="version-file"
            class="input"
            type="file"
            accept=".ttl,text/turtle"
            aria-required="true"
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
            @click="router.push(`/vocabularies/${encodeURIComponent(name)}`)"
          />
        </div>
      </form>
    </template>
  </div>
</template>
