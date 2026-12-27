<script setup lang="ts">
import { reactive, ref } from "vue";
import { useRouter } from "vue-router";
import Button from "primevue/button";
import InputText from "primevue/inputtext";
import Textarea from "primevue/textarea";
import ProblemReport from "../components/ProblemReport.vue";
import { apiFetch, errorText, ApiError } from "../api";
import { isAdmin } from "../auth";
import { useFileValidation } from "../fileValidation";
import { created } from "../notification";
import type { Issue, VocabularyVersion } from "../types";

const router = useRouter();
const admin = isAdmin();
const values = reactive({ name: "", description: "" });
const errors = reactive({ name: "", description: "" });
const file = ref<File>();
const issues = ref<Issue[]>([]);
const serverError = ref("");
const submitting = ref(false);
const { uploadError, uploadSuccess, validateFile } = useFileValidation();

function validateName(): boolean {
  const name = values.name.trim();
  errors.name =
    name.length < 3 || name.length > 64 || !/^[A-Z][a-zA-Z0-9]*$/.test(name)
      ? "Name must be 3 to 64 characters, start with an uppercase letter, and contain only letters and digits."
      : "";
  return !errors.name;
}

function validateDescription(): boolean {
  const description = values.description.trim();
  errors.description =
    description.length < 1 || description.length > 1000
      ? "Description is required and must contain at most 1000 characters."
      : "";
  return !errors.description;
}

async function chooseFile(event: Event): Promise<void> {
  file.value = (event.target as HTMLInputElement).files?.[0];
  await validateFile(file.value);
}

function focusFirstError(): void {
  const id = errors.name
    ? "name"
    : errors.description
      ? "description"
      : "vocabulary-file";
  document.getElementById(id)?.focus();
}

async function submit(): Promise<void> {
  issues.value = [];
  serverError.value = "";
  const nameValid = validateName();
  const descriptionValid = validateDescription();
  const fileValid = await validateFile(file.value);
  if (!nameValid || !descriptionValid || !fileValid) {
    focusFirstError();
    return;
  }
  submitting.value = true;
  const body = new FormData();
  body.append("name", values.name.trim());
  body.append("description", values.description.trim());
  body.append("changelog", "Initial version.");
  body.append("vocabularyFile", file.value as File, (file.value as File).name);
  try {
    const result = await apiFetch<VocabularyVersion>("/v1/vocabularies", {
      method: "POST",
      body,
    });
    created(result.name, result.version, result.validationWarnings || []);
    await router.push(`/vocabularies/${result.name}`);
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
  <h1>New vocabulary</h1>
  <p v-if="!admin" role="alert">
    You are not authorized to perform this action.
  </p>
  <template v-else>
    <ProblemReport :issues="issues" />
    <p v-if="serverError" role="alert">{{ serverError }}</p>
    <form @submit.prevent="submit">
      <div class="field">
        <label for="name">Name <span aria-hidden="true">*</span></label>
        <InputText
          id="name"
          v-model="values.name"
          aria-required="true"
          :maxlength="64"
          @blur="validateName"
        />
        <p class="field-error">{{ errors.name }}</p>
      </div>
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
        <label for="vocabulary-file"
          >Vocabulary file <span aria-hidden="true">*</span></label
        >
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
          @click="router.push('/vocabularies')"
        />
      </div>
    </form>
  </template>
</template>
