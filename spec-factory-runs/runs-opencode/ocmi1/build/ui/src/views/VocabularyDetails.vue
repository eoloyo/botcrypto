<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import Button from "primevue/button";
import ActionsMenu from "../components/ActionsMenu.vue";
import ProblemReport from "../components/ProblemReport.vue";
import { apiFetch, downloadFile, errorText, ApiError } from "../api";
import { isAdmin } from "../auth";
import { statusLabel, utcDate } from "../format";
import { notification } from "../notification";
import type { Page, Vocabulary, VocabularyVersion } from "../types";

const route = useRoute();
const router = useRouter();
const vocabulary = ref<Vocabulary>();
const versions = ref<VocabularyVersion[]>([]);
const loading = ref(false);
const errorMessage = ref("");
const notFound = ref(false);
const admin = isAdmin();
const vocabularyWarning =
  "This vocabulary is deprecated. Its use is discouraged.";
const selectedVersion = computed(() => {
  const number = Number(route.params.version);
  return versions.value.find((version) => version.version === number);
});
const latestActive = computed(() =>
  versions.value
    .filter((version) => version.status === "ACTIVE")
    .reduce((highest, version) => Math.max(highest, version.version), 0),
);

async function load(): Promise<void> {
  loading.value = true;
  errorMessage.value = "";
  notFound.value = false;
  vocabulary.value = undefined;
  versions.value = [];
  const name = String(route.params.name);
  try {
    vocabulary.value = await apiFetch<Vocabulary>(`/v1/vocabularies/${name}`);
    let page = 1;
    let totalPages = 1;
    const all: VocabularyVersion[] = [];
    do {
      const result = await apiFetch<Page<VocabularyVersion>>(
        `/v1/vocabularies/${name}/versions?page=${page}&pageSize=100`,
      );
      all.push(...result.items);
      totalPages = result.totalPages;
      page++;
    } while (page <= totalPages);
    versions.value = all;
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      notFound.value = true;
      errorMessage.value = "Vocabulary not found.";
    } else if (error instanceof ApiError && error.status === 403) {
      errorMessage.value = errorText(error);
    } else {
      errorMessage.value = `The version history could not be loaded. ${errorText(error)}`;
    }
  } finally {
    loading.value = false;
  }
}

function effectivelyDeprecated(version: VocabularyVersion): boolean {
  return (
    version.status === "DEPRECATED" || vocabulary.value?.status === "DEPRECATED"
  );
}

function showLatestActive(version: VocabularyVersion): boolean {
  return (
    effectivelyDeprecated(version) &&
    vocabulary.value?.status === "ACTIVE" &&
    latestActive.value > 0 &&
    latestActive.value !== version.version
  );
}

async function download(version: VocabularyVersion): Promise<void> {
  errorMessage.value = "";
  try {
    await downloadFile(
      `/v1/content/${version.name}/versions/${version.version}`,
      `${version.name}-v${version.version}.ttl`,
    );
  } catch (error) {
    errorMessage.value = errorText(error);
  }
}

watch(() => route.params.name, load, { immediate: true });
</script>

<template>
  <RouterLink to="/vocabularies">Back to vocabulary list</RouterLink>
  <p v-if="loading" role="status">Loading version history.</p>
  <p v-if="errorMessage" role="alert">{{ errorMessage }}</p>
  <template v-if="vocabulary">
    <h1>Vocabulary details</h1>
    <h2>{{ vocabulary.name }}</h2>
    <p>Status: {{ statusLabel(vocabulary.status) }}</p>
    <p>{{ vocabulary.description }}</p>
    <p v-if="vocabulary.status === 'DEPRECATED'" role="status" class="banner">
      {{ vocabularyWarning }}
    </p>
    <Button
      v-if="admin"
      label="Update"
      type="button"
      @click="router.push(`/vocabularies/${vocabulary.name}/versions/new`)"
    />
    <ProblemReport :warnings="notification.warnings" />
    <h2>Version history</h2>
    <table>
      <thead>
        <tr>
          <th scope="col">Version</th>
          <th scope="col">Status</th>
          <th scope="col">Date created</th>
          <th scope="col">Description</th>
          <th scope="col">Change log</th>
          <th scope="col">Actions</th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="version in versions"
          :key="version.version"
          :aria-current="
            selectedVersion?.version === version.version ? 'true' : undefined
          "
        >
          <td>
            <RouterLink
              :to="`/vocabularies/${vocabulary.name}/versions/${version.version}`"
              >{{ version.version }}</RouterLink
            >
          </td>
          <td>
            {{ statusLabel(version.status) }}
            <div v-if="effectivelyDeprecated(version)">
              <span>This version is deprecated.</span>
              <RouterLink
                v-if="showLatestActive(version)"
                :to="`/vocabularies/${vocabulary.name}/versions/${latestActive}`"
                >Latest ACTIVE version: {{ latestActive }}</RouterLink
              >
            </div>
          </td>
          <td>{{ utcDate(version.creationDate) }}</td>
          <td>{{ version.description }}</td>
          <td>{{ version.changelog }}</td>
          <td>
            <ActionsMenu
              :label="`Actions for version ${version.version}`"
              :items="[{ label: 'Download', value: 'download' }]"
              @select="download(version)"
            />
          </td>
        </tr>
      </tbody>
    </table>
    <section
      v-if="selectedVersion"
      :aria-label="`Version ${selectedVersion.version}`"
      class="report"
    >
      <h2>Version {{ selectedVersion.version }}</h2>
      <dl>
        <dt>Version</dt>
        <dd>{{ selectedVersion.version }}</dd>
        <dt>Status</dt>
        <dd>{{ statusLabel(selectedVersion.status) }}</dd>
        <dt>Date created</dt>
        <dd>{{ utcDate(selectedVersion.creationDate) }}</dd>
        <dt>Creator</dt>
        <dd>{{ selectedVersion.createdBy }}</dd>
        <dt>Description</dt>
        <dd>{{ selectedVersion.description }}</dd>
        <dt>Change log</dt>
        <dd>{{ selectedVersion.changelog }}</dd>
      </dl>
      <div v-if="effectivelyDeprecated(selectedVersion)">
        <span>This version is deprecated.</span>
        <RouterLink
          v-if="showLatestActive(selectedVersion)"
          :to="`/vocabularies/${vocabulary.name}/versions/${latestActive}`"
          >Latest ACTIVE version: {{ latestActive }}</RouterLink
        >
      </div>
      <Button
        label="Download"
        type="button"
        @click="download(selectedVersion)"
      />
    </section>
  </template>
</template>
