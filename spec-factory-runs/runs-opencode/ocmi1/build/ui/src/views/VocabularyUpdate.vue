<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import Button from "primevue/button";
import Textarea from "primevue/textarea";
import ProblemReport from "../components/ProblemReport.vue";
import { apiContent, apiFetch, errorText, ApiError } from "../api";
import { isAdmin } from "../auth";
import { useFileValidation } from "../fileValidation";
import { created } from "../notification";
import type { Issue, Vocabulary, VocabularyVersion } from "../types";

const route = useRoute();
const router = useRouter();
const admin = isAdmin();
const vocabulary = ref<Vocabulary>();
const currentContent = ref<Blob>();
const values = reactive({ description: "", changelog: "" });
const errors = reactive({ description: "", changelog: "" });
const file = ref<File>();
const issues = ref<Issue[]>([]);
const serverError = ref("");
const submitting = ref(false);
const { uploadError, uploadSuccess, validateFile } = useFileValidation();

onMounted(async () => {
  if (!admin) return;
  const name = String(route.params.name);
  try {
    vocabulary.value = await apiFetch<Vocabulary>(`/v1/vocabularies/${name}`);
    values.description = vocabulary.value.description;
    currentContent.value = await apiContent(`/v1/content/${name}`);
  } catch (error) {
    serverError.value = errorText(error);
  }
});

function validateDescription(): boolean {
  const description = values.description.trim();
  errors.description =
    description.length < 1 || description.length > 1000
      ? "Description is required and must contain at most 1000 characters."
      : "";
  return !errors.description;
}

function validateChangelog(): boolean {
  const changelog = values.changelog.trim();
  errors.changelog =
    changelog.length < 1 || changelog.length > 1000
      ? "Change log is required and must contain at most 1000 characters."
      : "";
  return !errors.changelog;
}

async function chooseFile(event: Event): Promise<void> {
  file.value = (event.target as HTMLInputElement).files?.[0];
  await validateFile(file.value, false);
}

async function submit(): Promise<void> {
  issues.value = [];
  serverError.value = "";
  const descriptionValid = validateDescription();
  const changelogValid = validateChangelog();
  const fileValid = file.value
    ? await validateFile(file.value)
    : await validateFile(undefined, !currentContent.value);
  if (!descriptionValid || !changelogValid || !fileValid) {
    const id = !descriptionValid
      ? "description"
      : !changelogValid
        ? "changelog"
        : "vocabulary-file";
    document.getElementById(id)?.focus();
    return;
  }
  const name = String(route.params.name);
  const upload =
    file.value ||
    new File([currentContent.value as Blob], `${name}.ttl`, {
      type: "text/turtle",
    });
  const body = new FormData();
  body.append("description", values.description.trim());
  body.append("changelog", values.changelog.trim());
  body.append("vocabularyFile", upload, upload.name);
  submitting.value = true;
  try {
    const result = await apiFetch<VocabularyVersion>(
      `/v1/vocabularies/${name}/versions`,
      { method: "POST", body },
    );
    created(result.name, result.version, result.validationWarnings || []);
    await router.push(result.href);
  } catch (error) {
    if (
      error instanceof ApiError &&
      error.status === 400 &&
      error.issues.length
    ) {
      issues.value = error.issues;
    } else {
      serverError.value = errorText(error);
    }
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <h1>Update vocabulary</h1>
  <p v-if="!admin" role="alert">
    You are not authorized to perform this action.
  </p>
  <template v-else>
    <ProblemReport :issues="issues" />
    <p v-if="serverError" role="alert">{{ serverError }}</p>
    <p v-if="vocabulary">
      Submitting creates version {{ vocabulary.version + 1 }} and deprecates
      every older ACTIVE version.
    </p>
    <form @submit.prevent="submit">
      <div class="field">
        <label for="description"
          >Description <span aria-hidden="true">*</span></label
        >
        <Textarea
          id="description"
          v-model="values.description"
          aria-required="true"
          :maxlength="1000"
          @blur="validateDescription"
        />
        <p class="field-error">{{ errors.description }}</p>
      </div>
      <div class="field">
        <label for="changelog"
          >Change log <span aria-hidden="true">*</span></label
        >
        <Textarea
          id="changelog"
          v-model="values.changelog"
          aria-required="true"
          :maxlength="1000"
          @blur="validateChangelog"
        />
        <p class="field-error">{{ errors.changelog }}</p>
      </div>
      <div class="field">
        <label for="vocabulary-file"
          >Vocabulary file <span aria-hidden="true">*</span></label
        >
        <p v-if="vocabulary && !file">
          {{ vocabulary.name }}.ttl (current content)
        </p>
        <input
          id="vocabulary-file"
          type="file"
          accept=".ttl,text/turtle"
          aria-required="true"
          @change="chooseFile"
        />
        <p class="field-error">{{ uploadError }}</p>
        <p v-if="uploadSuccess" role="status">{{ uploadSuccess }}</p>
      </div>
      <div class="actions">
        <Button
          label="Submit"
          type="submit"
          :disabled="submitting || !!uploadError"
        />
        <Button
          label="Cancel"
          type="button"
          @click="router.push(`/vocabularies/${String(route.params.name)}`)"
        />
      </div>
    </form>
  </template>
</template>
