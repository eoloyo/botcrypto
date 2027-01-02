<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Button from 'primevue/button';
import { ApiError } from '@/api/client';
import {
  downloadVocabularyVersionContent,
  getVocabulary,
  getVocabularyVersion,
  getVocabularyVersions,
  updateVocabularyStatus,
} from '@/api/endpoints';
import type {
  ValidationWarning,
  Vocabulary,
  VocabularyStatus,
  VocabularyVersion,
} from '@/api/types';
import { isAdmin } from '@/auth';
import ActionsMenu from '@/components/ActionsMenu.vue';
import ConfirmDialog from '@/components/ConfirmDialog.vue';
import NoticeMessage from '@/components/NoticeMessage.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import StatusBadge from '@/components/StatusBadge.vue';
import ValidationWarnings from '@/components/ValidationWarnings.vue';
import { consumeFlash } from '@/stores/flash';
import { saveDownload } from '@/utils/download';
import {
  HISTORY_LOAD_ERROR_TEXT,
  VERSION_DEPRECATED_TEXT,
  VOCABULARY_DEPRECATED_TEXT,
  VOCABULARY_NOT_FOUND_TEXT,
  errorMessage,
  problemDetailMessage,
  statusChangeErrorMessage,
} from '@/utils/errorTexts';
import { formatDateTime, statusLabel } from '@/utils/format';
import { isValidVocabularyName } from '@/utils/validation';

// The vocabulary details screen (route /vocabularies/<Name>, D31, D35). One screen
// holds the header and the version history; a selected version opens a panel
// (D163). Also serves /vocabularies/<Name>/versions/<n>.

const route = useRoute();
const router = useRouter();

const vocabularyName = computed(() => String(route.params.name ?? ''));
const selectedVersionParam = computed(() => {
  const raw = route.params.version;
  return raw === undefined ? null : Number(raw);
});

const vocabulary = ref<Vocabulary | null>(null);
const versions = ref<VocabularyVersion[]>([]);
const selectedVersion = ref<VocabularyVersion | null>(null);
const loading = ref(false);
const loadError = ref('');
const notFound = ref(false);
const notice = ref('');
const warnings = ref<ValidationWarning[]>([]);
const actionError = ref('');
const statusError = ref('');

// The latest ACTIVE version is the highest-numbered version with status ACTIVE (D5).
const latestActiveVersion = computed(() => {
  const active = versions.value.filter((version) => version.status === 'ACTIVE');
  if (active.length === 0) return null;
  return Math.max(...active.map((version) => version.version));
});

// A version counts as deprecated when its own status is DEPRECATED or its vocabulary
// status is DEPRECATED ('effectively deprecated', D3).
function isEffectivelyDeprecated(version: VocabularyVersion): boolean {
  return version.status === 'DEPRECATED' || vocabulary.value?.status === 'DEPRECATED';
}

// D36, D64, D118: the warning of an effectively deprecated version, with the whole
// text 'Latest ACTIVE version: <n>' as one link when one exists. No link for a
// version of a DEPRECATED vocabulary and never a link to the version itself.
// The link has a permanent underline so it stays distinguishable from the
// surrounding warning text without relying on color alone (WCAG 1.4.1).
function latestActiveLink(version: VocabularyVersion): number | null {
  if (vocabulary.value?.status !== 'ACTIVE') return null;
  const latest = latestActiveVersion.value;
  if (latest === null || latest === version.version) return null;
  return latest;
}

async function loadAllVersions(name: string): Promise<VocabularyVersion[]> {
  // D35: load with pageSize 100 and fetch further pages when total is higher.
  const collected: VocabularyVersion[] = [];
  let page = 1;
  for (;;) {
    const response = await getVocabularyVersions(name, page, 100);
    collected.push(...response.items);
    if (
      collected.length >= response.total ||
      response.items.length === 0 ||
      page >= response.totalPages
    ) {
      break;
    }
    page += 1;
  }
  return collected;
}

async function selectVersionFromRoute(): Promise<void> {
  const wanted = selectedVersionParam.value;
  selectedVersion.value = null;
  if (wanted === null) return;
  const found = versions.value.find((version) => version.version === wanted);
  if (found) {
    selectedVersion.value = found;
    return;
  }
  try {
    selectedVersion.value = await getVocabularyVersion(vocabularyName.value, wanted);
  } catch (error) {
    actionError.value = problemDetailMessage(error);
  }
}

async function load(): Promise<void> {
  loading.value = true;
  loadError.value = '';
  notFound.value = false;
  // D49: an invalid path name is rejected by the API with 400. The UI knows the
  // name rules (D37), so it shows the not-found text without sending a request.
  if (!isValidVocabularyName(vocabularyName.value)) {
    notFound.value = true;
    loading.value = false;
    return;
  }
  try {
    vocabulary.value = await getVocabulary(vocabularyName.value);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      notFound.value = true;
    } else {
      loadError.value = errorMessage(error, HISTORY_LOAD_ERROR_TEXT);
    }
    loading.value = false;
    return;
  }
  try {
    versions.value = await loadAllVersions(vocabularyName.value);
  } catch (error) {
    loadError.value = errorMessage(error, HISTORY_LOAD_ERROR_TEXT);
    loading.value = false;
    return;
  }
  await selectVersionFromRoute();
  loading.value = false;
}

watch(selectedVersionParam, () => {
  void selectVersionFromRoute();
});

watch(vocabularyName, () => {
  void load();
});

// Status change (D60, D72) with the confirmation dialog of D209.
const confirmOpen = ref(false);

const confirmText = computed(() => {
  const current = vocabulary.value;
  if (!current) return '';
  return current.status === 'ACTIVE'
    ? `Do you want to deprecate '${current.name}'?`
    : `Do you want to activate '${current.name}'?`;
});

function askStatusChange(): void {
  statusError.value = '';
  confirmOpen.value = true;
}

function cancelStatusChange(): void {
  confirmOpen.value = false;
}

async function confirmStatusChange(): Promise<void> {
  const current = vocabulary.value;
  confirmOpen.value = false;
  if (!current) return;
  const newStatus: VocabularyStatus = current.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE';
  try {
    vocabulary.value = await updateVocabularyStatus(current.name, newStatus);
    // D214: the vocabulary status change cascades to the versions, so the version list and
    // the open version panel must show the new statuses.
    versions.value = await loadAllVersions(current.name);
    if (selectedVersion.value) {
      selectedVersion.value =
        versions.value.find((version) => version.version === selectedVersion.value?.version) ??
        (await getVocabularyVersion(current.name, selectedVersion.value.version));
    }
    notice.value = `Status of ${current.name} changed to ${statusLabel(newStatus)}.`;
    statusError.value = '';
  } catch (error) {
    statusError.value = statusChangeErrorMessage(error);
  }
}

async function downloadVersion(version: VocabularyVersion): Promise<void> {
  try {
    await saveDownload(
      downloadVocabularyVersionContent(vocabularyName.value, version.version),
      `${vocabularyName.value}-v${version.version}.ttl`,
    );
    actionError.value = '';
  } catch (error) {
    actionError.value = problemDetailMessage(error);
  }
}

function versionActions(version: VocabularyVersion): { label: string; action: () => void }[] {
  return [{ label: 'Download', action: () => void downloadVersion(version) }];
}

onMounted(() => {
  // After a successful creation or new version the notification and the validation
  // warnings are shown here (D14, D72, D113, D180).
  const flash = consumeFlash();
  if (flash.notice) {
    notice.value = flash.notice;
    warnings.value = flash.warnings;
  }
  void load();
});
</script>

<template>
  <section>
    <p class="mb-4">
      <RouterLink to="/vocabularies" class="text-blue-700 hover:underline">
        Back to vocabulary list
      </RouterLink>
    </p>

    <ProblemAlert v-if="notFound" :message="VOCABULARY_NOT_FOUND_TEXT" />
    <ProblemAlert v-if="loadError" :message="loadError" />
    <ProblemAlert v-if="actionError" :message="actionError" />
    <ProblemAlert v-if="statusError" :message="statusError" />

    <template v-if="vocabulary">
      <div class="mb-4 flex flex-wrap items-start justify-between gap-2">
        <div>
          <h1 class="text-xl font-semibold">{{ vocabulary.name }}</h1>
          <p class="mt-1 flex items-center gap-2">
            <StatusBadge :status="vocabulary.status" />
            <span class="text-sm text-gray-600">Latest version: {{ vocabulary.version }}</span>
          </p>
          <p class="mt-2 max-w-3xl">{{ vocabulary.description }}</p>
        </div>
        <div v-if="isAdmin" class="flex gap-2">
          <Button
            label="Update"
            class="rounded border border-gray-400 px-3 py-2 text-sm hover:bg-gray-100"
            @click="
              router.push(`/vocabularies/${encodeURIComponent(vocabulary.name)}/versions/new`)
            "
          />
          <Button
            :label="vocabulary.status === 'ACTIVE' ? 'Deprecate' : 'Activate'"
            class="rounded border border-gray-400 px-3 py-2 text-sm hover:bg-gray-100"
            @click="askStatusChange"
          />
        </div>
      </div>

      <div
        v-if="vocabulary.status === 'DEPRECATED'"
        role="status"
        class="mb-4 rounded border border-yellow-300 bg-yellow-50 p-3 text-yellow-800"
      >
        {{ VOCABULARY_DEPRECATED_TEXT }}
      </div>

      <NoticeMessage v-if="notice" :message="notice" />
      <ValidationWarnings v-if="warnings.length > 0" :warnings="warnings" />

      <h2 class="mb-2 mt-6 text-lg font-semibold">Version history</h2>
      <p v-if="loading" class="my-4">Loading...</p>
      <table
        v-else-if="versions.length > 0"
        class="w-full border-collapse border border-gray-300 bg-white"
      >
        <thead>
          <tr class="border-b border-gray-300 bg-gray-100">
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Version</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Status</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Date created</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Description</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Change log</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="version in versions"
            :key="version.version"
            class="border-b border-gray-200"
            :aria-current="selectedVersionParam === version.version ? 'true' : undefined"
          >
            <td class="px-3 py-2 text-sm">
              <RouterLink
                :to="`/vocabularies/${encodeURIComponent(vocabulary.name)}/versions/${version.version}`"
                class="text-blue-700 hover:underline"
              >
                {{ version.version }}
              </RouterLink>
            </td>
            <td class="px-3 py-2 text-sm">
              <StatusBadge :status="version.status" />
              <p v-if="isEffectivelyDeprecated(version)" class="mt-1 text-sm text-yellow-800">
                {{ VERSION_DEPRECATED_TEXT }}
                <RouterLink
                  v-if="latestActiveLink(version)"
                  :to="`/vocabularies/${encodeURIComponent(vocabulary.name)}/versions/${latestActiveLink(version)}`"
                  class="text-blue-700 underline"
                >
                  Latest ACTIVE version: {{ latestActiveLink(version) }}
                </RouterLink>
              </p>
            </td>
            <td class="px-3 py-2 text-sm">{{ formatDateTime(version.creationDate) }}</td>
            <td class="px-3 py-2 text-sm">{{ version.description }}</td>
            <td class="px-3 py-2 text-sm">{{ version.changelog }}</td>
            <td class="px-3 py-2 text-sm">
              <ActionsMenu :label="`version ${version.version}`" :items="versionActions(version)" />
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else-if="!loading && !loadError" class="my-4">No versions found.</p>

      <section
        v-if="selectedVersion"
        :aria-label="`Version ${selectedVersion.version}`"
        class="mt-6 rounded border border-gray-300 bg-white p-4"
      >
        <h2 class="mb-2 text-lg font-semibold">Version {{ selectedVersion.version }}</h2>
        <dl class="grid grid-cols-1 gap-2 text-sm sm:grid-cols-2">
          <dt class="font-medium">Version</dt>
          <dd>{{ selectedVersion.version }}</dd>
          <dt class="font-medium">Status</dt>
          <dd><StatusBadge :status="selectedVersion.status" /></dd>
          <dt class="font-medium">Date created</dt>
          <dd>{{ formatDateTime(selectedVersion.creationDate) }}</dd>
          <dt class="font-medium">Creator</dt>
          <dd>{{ selectedVersion.createdBy }}</dd>
          <dt class="font-medium">Description</dt>
          <dd>{{ selectedVersion.description }}</dd>
          <dt class="font-medium">Change log</dt>
          <dd>{{ selectedVersion.changelog }}</dd>
        </dl>
        <p v-if="isEffectivelyDeprecated(selectedVersion)" class="mt-2 text-sm text-yellow-800">
          {{ VERSION_DEPRECATED_TEXT }}
          <RouterLink
            v-if="latestActiveLink(selectedVersion)"
            :to="`/vocabularies/${encodeURIComponent(vocabulary.name)}/versions/${latestActiveLink(selectedVersion)}`"
            class="text-blue-700 underline"
          >
            Latest ACTIVE version: {{ latestActiveLink(selectedVersion) }}
          </RouterLink>
        </p>
        <Button
          label="Download"
          class="mt-4 rounded border border-gray-400 px-3 py-2 text-sm hover:bg-gray-100"
          @click="downloadVersion(selectedVersion)"
        />
      </section>
    </template>

    <ConfirmDialog
      :open="confirmOpen"
      title="Update vocabulary status"
      :text="confirmText"
      @confirm="confirmStatusChange"
      @cancel="cancelStatusChange"
    />
  </section>
</template>
