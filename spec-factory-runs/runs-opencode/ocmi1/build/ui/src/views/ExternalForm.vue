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
import { inform } from "../notification";
import type { ExternalVocabulary, Issue } from "../types";

const router = useRouter();
const admin = isAdmin();
const values = reactive({
  name: "",
  namespaceUri: "",
  aliases: "",
  description: "",
});
const errors = reactive({
  name: "",
  namespaceUri: "",
  aliases: "",
  description: "",
});
const file = ref<File>();
const issues = ref<Issue[]>([]);
const serverError = ref("");
const submitting = ref(false);
const { uploadError, uploadSuccess, validateFile } = useFileValidation();

function validUri(value: string): boolean {
  if (!value || /\s/.test(value)) return false;
  try {
    return Boolean(new URL(value).protocol);
  } catch {
    return false;
  }
}

function validateName(): boolean {
  const name = values.name.trim();
  errors.name =
    name.length < 3 || name.length > 64 || !/^[A-Z][a-zA-Z0-9]*$/.test(name)
      ? "Name must be 3 to 64 characters, start with an uppercase letter, and contain only letters and digits."
      : "";
  return !errors.name;
}

function validateNamespace(): boolean {
  errors.namespaceUri = validUri(values.namespaceUri.trim())
    ? ""
    : "Namespace URI must be an absolute URI with a scheme.";
  return !errors.namespaceUri;
}

function aliasValues(): string[] {
  return values.aliases
    .split("\n")
    .map((value) => value.trim())
    .filter(Boolean);
}

function validateAliases(): boolean {
  const aliases = aliasValues();
  const normalized = aliases.map((value) => value.replace(/[#/]+$/, ""));
  errors.aliases =
    aliases.length > 20
      ? "At most 20 alias URIs are allowed."
      : aliases.some((value) => !validUri(value))
        ? "Each alias URI must be an absolute URI with a scheme."
        : new Set(normalized).size !== normalized.length ||
            normalized.includes(
              values.namespaceUri.trim().replace(/[#/]+$/, ""),
            )
          ? "Alias URIs must be unique and different from the namespace URI."
          : "";
  return !errors.aliases;
}

function validateDescription(): boolean {
  errors.description =
    values.description.trim().length > 1000
      ? "Description must contain at most 1000 characters."
      : "";
  return !errors.description;
}

async function chooseFile(event: Event): Promise<void> {
  file.value = (event.target as HTMLInputElement).files?.[0];
  await validateFile(file.value);
}

async function submit(): Promise<void> {
  issues.value = [];
  serverError.value = "";
  const checks = [
    validateName(),
    validateNamespace(),
    validateAliases(),
    validateDescription(),
  ];
  const fileValid = await validateFile(file.value);
  if (checks.some((valid) => !valid) || !fileValid) {
    const id = errors.name
      ? "name"
      : errors.namespaceUri
        ? "namespace-uri"
        : errors.aliases
          ? "alias-uris"
          : errors.description
            ? "description"
            : "vocabulary-file";
    document.getElementById(id)?.focus();
    return;
  }
  const body = new FormData();
  body.append("name", values.name.trim());
  body.append("namespaceUri", values.namespaceUri.trim());
  aliasValues().forEach((alias) => body.append("aliasUris", alias));
  if (values.description.trim()) {
    body.append("description", values.description.trim());
  }
  body.append("vocabularyFile", file.value as File, (file.value as File).name);
  submitting.value = true;
  try {
    const result = await apiFetch<ExternalVocabulary>(
      "/v1/external-vocabularies",
      {
        method: "POST",
        body,
      },
    );
    inform(`External vocabulary ${result.name} was registered.`);
    await router.push("/external-vocabularies");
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
  <h1>Register external vocabulary</h1>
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
        <label for="namespace-uri"
          >Namespace URI <span aria-hidden="true">*</span></label
        >
        <InputText
          id="namespace-uri"
          v-model="values.namespaceUri"
          aria-required="true"
          @blur="validateNamespace"
        />
        <p class="field-error">{{ errors.namespaceUri }}</p>
      </div>
      <div class="field">
        <label for="alias-uris">Alias URIs</label>
        <Textarea
          id="alias-uris"
          v-model="values.aliases"
          aria-describedby="alias-help"
          @blur="validateAliases"
        />
        <p id="alias-help">One URI per line.</p>
        <p class="field-error">{{ errors.aliases }}</p>
      </div>
      <div class="field">
        <label for="description">Description</label>
        <Textarea
          id="description"
          v-model="values.description"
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
          @click="router.push('/external-vocabularies')"
        />
      </div>
    </form>
  </template>
</template>
