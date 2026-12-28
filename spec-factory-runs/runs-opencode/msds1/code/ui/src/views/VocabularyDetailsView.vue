<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import Button from 'primevue/button';
import {
  ApiError,
  downloadVocabularyContent,
  getVersion,
  getVocabulary,
  listVersions,
  patchVocabularyStatus,
  saveBlob,
  type Vocabulary,
  type VocabularyVersion,
} from '../api';
import { flash, setSuccessFlash } from '../flash';
import { formatUtc } from '../dates';
import { isAdmin } from '../auth';
import { mapProblem, type ProblemView } from '../problems';
import ProblemAlert from '../components/ProblemAlert.vue';
import ValidationWarnings from '../components/ValidationWarnings.vue';
import ActionsMenu from '../components/ActionsMenu.vue';
import ConfirmDialog from '../components/ConfirmDialog.vue';

const route = useRoute();
const router = useRouter();

const vocabulary = ref<Vocabulary | null>(null);
const versions = ref<VocabularyVersion[]>([]);
const fetchedVersion = ref<VocabularyVersion | null>(null);
const notFound = ref(false);
const loadProblem = ref<ProblemView | null>(null);
const versionProblem = ref<ProblemView | null>(null);
const dialogVisible = ref(false);

const name = computed(() => String(route.params.name ?? ''));
const selectedVersionNumber = computed(() => {
  const raw = route.params.version;
  if (raw === undefined || raw === null || raw === '') {
    return null;
  }
  const parsed = Number(String(raw));
  return Number.isInteger(parsed) ? parsed : null;
});

const selectedVersion = computed<VocabularyVersion | null>(() => {
  const n = selectedVersionNumber.value;
  if (n === null) {
    return null;
  }
  return (
    versions.value.find((v) => v.version === n) ??
    (fetchedVersion.value && fetchedVersion.value.version === n ? fetchedVersion.value : null)
  );
});

const latestActive = computed<number | null>(() => {
  if (!vocabulary.value || vocabulary.value.status !== 'ACTIVE') {
    return null;
  }
  let max: number | null = null;
  for (const version of versions.value) {
    if (version.status === 'ACTIVE' && (max === null || version.version > max)) {
      max = version.version;
    }
  }
  return max;
});

const showWarnings = computed(() => flash.path === route.path && flash.warnings.length > 0);
const deprecationBanner = 'This vocabulary is deprecated. Its use is discouraged.';
const versionDeprecationText = 'This version is deprecated.';

function isEffectivelyDeprecated(version: VocabularyVersion): boolean {
  return version.status === 'DEPRECATED' || vocabulary.value?.status === 'DEPRECATED';
}

function activeRecommendation(version: VocabularyVersion): number | null {
  if (!vocabulary.value || vocabulary.value.status !== 'ACTIVE') {
    return null;
  }
  if (!isEffectivelyDeprecated(version)) {
    return null;
  }
  if (latestActive.value === null || latestActive.value === version.version) {
    return null;
  }
  return latestActive.value;
}

async function load() {
  notFound.value = false;
  loadProblem.value = null;
  versionProblem.value = null;
  fetchedVersion.value = null;
  vocabulary.value = null;
  versions.value = [];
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
    let page = 1;
    let totalPages = 1;
    const all: VocabularyVersion[] = [];
    do {
      const response = await listVersions(name.value, { page, pageSize: 100 });
      all.push(...response.items);
      totalPages = response.totalPages;
      page += 1;
    } while (page <= totalPages);
    versions.value = all;
  } catch (error) {
    loadProblem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'details')
        : mapProblem(null, 'details');
    return;
  }
  await ensureSelectedVersion();
}

async function ensureSelectedVersion() {
  const n = selectedVersionNumber.value;
  versionProblem.value = null;
  if (n === null || versions.value.some((v) => v.version === n)) {
    return;
  }
  try {
    fetchedVersion.value = await getVersion(name.value, n);
  } catch (error) {
    versionProblem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'generic')
        : mapProblem(null, 'generic');
  }
}

async function downloadVersion(version: VocabularyVersion) {
  try {
    const blob = await downloadVocabularyContent(name.value, version.version);
    saveBlob(blob, `${name.value}-v${version.version}.ttl`);
  } catch (error) {
    loadProblem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'details')
        : mapProblem(null, 'details');
  }
}

async function onVersionAction(version: VocabularyVersion, key: string) {
  if (key === 'download') {
    await downloadVersion(version);
  }
}

async function confirmStatusChange() {
  const vocab = vocabulary.value;
  if (!vocab) {
    return;
  }
  const newStatus: 'ACTIVE' | 'DEPRECATED' = vocab.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE';
  dialogVisible.value = false;
  try {
    await patchVocabularyStatus(vocab.name, newStatus);
    const display = newStatus === 'ACTIVE' ? 'Active' : 'Deprecated';
    await load();
    setSuccessFlash(route.path, `Status of ${vocab.name} changed to ${display}.`);
  } catch (error) {
    loadProblem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'statusChange')
        : mapProblem(null, 'statusChange');
  }
}

const dialogText = computed(() => {
  if (!vocabulary.value) {
    return '';
  }
  if (vocabulary.value.status === 'ACTIVE') {
    return `Do you want to deprecate '${vocabulary.value.name}'?`;
  }
  return `Do you want to activate '${vocabulary.value.name}'?`;
});

function statusLabel(status: string): string {
  return status === 'ACTIVE' ? 'Active' : 'Deprecated';
}

onMounted(() => {
  void load();
});

watch(
  () => route.params.name,
  () => {
    void load();
  },
);

watch(
  () => route.params.version,
  () => {
    void ensureSelectedVersion();
  },
);
</script>

<template>
  <div>
    <p class="mb-3">
      <RouterLink to="/vocabularies" class="underline">Back to vocabulary list</RouterLink>
    </p>

    <div v-if="notFound" role="alert" class="alert mb-4">Vocabulary not found.</div>
    <ProblemAlert v-if="loadProblem" :view="loadProblem" />

    <template v-if="vocabulary && !notFound">
      <div v-if="flash.path === route.path && flash.success" role="status" class="status-box mb-4">
        {{ flash.success }}
      </div>
      <ValidationWarnings v-if="showWarnings" :warnings="flash.warnings" />
      <div v-if="vocabulary.status === 'DEPRECATED'" role="status" class="status-box mb-4">
        {{ deprecationBanner }}
      </div>

      <div class="flex flex-wrap items-start justify-between gap-4 mb-4">
        <div>
          <h1 class="text-2xl font-bold">{{ vocabulary.name }}</h1>
          <p class="mt-1">
            <span
              class="badge"
              :class="vocabulary.status === 'ACTIVE' ? 'badge-active' : 'badge-deprecated'"
            >
              {{ statusLabel(vocabulary.status) }}
            </span>
          </p>
          <p class="mt-2">{{ vocabulary.description }}</p>
        </div>
        <div v-if="isAdmin()" class="flex gap-2">
          <Button
            label="Update"
            class="btn"
            type="button"
            @click="
              router.push(`/vocabularies/${encodeURIComponent(vocabulary.name)}/versions/new`)
            "
          />
          <Button
            :label="vocabulary.status === 'ACTIVE' ? 'Deprecate' : 'Activate'"
            class="btn"
            type="button"
            @click="dialogVisible = true"
          />
        </div>
      </div>

      <ProblemAlert v-if="versionProblem" :view="versionProblem" />

      <div class="card overflow-x-auto">
        <table class="table">
          <thead>
            <tr>
              <th>Version</th>
              <th>Status</th>
              <th>Date created</th>
              <th>Description</th>
              <th>Change log</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="version in versions"
              :key="version.version"
              :aria-current="selectedVersionNumber === version.version ? 'true' : undefined"
            >
              <td>
                <RouterLink
                  :to="`/vocabularies/${encodeURIComponent(name)}/versions/${version.version}`"
                  class="underline"
                >
                  {{ version.version }}
                </RouterLink>
              </td>
              <td>
                <span
                  class="badge"
                  :class="version.status === 'ACTIVE' ? 'badge-active' : 'badge-deprecated'"
                >
                  {{ statusLabel(version.status) }}
                </span>
                <div v-if="isEffectivelyDeprecated(version)" class="text-xs mt-1 text-amber-800">
                  {{ versionDeprecationText }}
                  <RouterLink
                    v-if="activeRecommendation(version) !== null"
                    :to="`/vocabularies/${encodeURIComponent(name)}/versions/${activeRecommendation(version)}`"
                    class="underline"
                  >
                    Latest ACTIVE version: {{ activeRecommendation(version) }}
                  </RouterLink>
                </div>
              </td>
              <td>{{ formatUtc(version.creationDate) }}</td>
              <td>{{ version.description }}</td>
              <td>{{ version.changelog }}</td>
              <td>
                <ActionsMenu
                  :button-label="`Actions for version ${version.version}`"
                  :actions="[{ key: 'download', label: 'Download' }]"
                  @action="(key) => onVersionAction(version, key)"
                />
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <section
        v-if="selectedVersion"
        :aria-label="`Version ${selectedVersion.version}`"
        class="card mt-4"
      >
        <h2 class="text-xl font-semibold mb-2">Version {{ selectedVersion.version }}</h2>
        <div v-if="isEffectivelyDeprecated(selectedVersion)" class="status-box mb-3">
          <span>{{ versionDeprecationText }}</span>
          <RouterLink
            v-if="activeRecommendation(selectedVersion) !== null"
            :to="`/vocabularies/${encodeURIComponent(name)}/versions/${activeRecommendation(selectedVersion)}`"
            class="underline ml-1"
          >
            Latest ACTIVE version: {{ activeRecommendation(selectedVersion) }}
          </RouterLink>
        </div>
        <dl class="grid grid-cols-1 md:grid-cols-2 gap-2 text-sm">
          <div>
            <dt class="font-semibold">Status</dt>
            <dd>{{ statusLabel(selectedVersion.status) }}</dd>
          </div>
          <div>
            <dt class="font-semibold">Date created</dt>
            <dd>{{ formatUtc(selectedVersion.creationDate) }}</dd>
          </div>
          <div>
            <dt class="font-semibold">Creator</dt>
            <dd>{{ selectedVersion.createdBy }}</dd>
          </div>
          <div>
            <dt class="font-semibold">Description</dt>
            <dd>{{ selectedVersion.description }}</dd>
          </div>
          <div>
            <dt class="font-semibold">Change log</dt>
            <dd>{{ selectedVersion.changelog }}</dd>
          </div>
        </dl>
        <div class="mt-3">
          <Button
            label="Download"
            class="btn"
            type="button"
            @click="downloadVersion(selectedVersion)"
          />
        </div>
      </section>

      <ConfirmDialog
        :visible="dialogVisible"
        title="Update vocabulary status"
        :text="dialogText"
        @confirm="confirmStatusChange"
        @cancel="dialogVisible = false"
      />
    </template>
  </div>
</template>
