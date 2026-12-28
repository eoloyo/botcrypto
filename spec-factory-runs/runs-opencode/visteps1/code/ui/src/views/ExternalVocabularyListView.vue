<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import Button from 'primevue/button';
import {
  deleteExternalVocabulary,
  downloadExternalVocabularyContent,
  getExternalVocabularies,
} from '@/api/endpoints';
import type { ExternalVocabulary } from '@/api/types';
import { isAdmin } from '@/auth';
import ConfirmDialog from '@/components/ConfirmDialog.vue';
import NoticeMessage from '@/components/NoticeMessage.vue';
import PagerControls from '@/components/PagerControls.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import { consumeFlash } from '@/stores/flash';
import { saveDownload } from '@/utils/download';
import { errorMessage, problemDetailMessage, writeErrorMessage } from '@/utils/errorTexts';
import { formatDateTime } from '@/utils/format';

// The external vocabularies screen (route /external-vocabularies, D210): the
// registered external vocabularies, paged as D22, in name order only.

const PAGE_SIZE = 20;

const router = useRouter();

const items = ref<ExternalVocabulary[]>([]);
const page = ref(1);
const totalPages = ref(0);
const total = ref(0);
const loading = ref(false);
const loadError = ref('');
const notice = ref('');
const actionError = ref('');

async function load(): Promise<void> {
  loading.value = true;
  loadError.value = '';
  try {
    const response = await getExternalVocabularies(page.value, PAGE_SIZE);
    items.value = response.items;
    page.value = response.page;
    totalPages.value = response.totalPages;
    total.value = response.total;
  } catch (error) {
    loadError.value = errorMessage(error, 'The external vocabulary list could not be loaded.');
  } finally {
    loading.value = false;
  }
}

function previousPage(): void {
  if (page.value > 1) {
    page.value -= 1;
    void load();
  }
}

function nextPage(): void {
  if (page.value < totalPages.value) {
    page.value += 1;
    void load();
  }
}

// Remove with the confirmation dialog of D209 (D210).
const confirmOpen = ref(false);
const confirmVocabulary = ref<ExternalVocabulary | null>(null);

const confirmText = computed(() => {
  const target = confirmVocabulary.value;
  return target ? `Do you want to remove '${target.name}'?` : '';
});

function askRemove(vocabulary: ExternalVocabulary): void {
  actionError.value = '';
  confirmVocabulary.value = vocabulary;
  confirmOpen.value = true;
}

function cancelRemove(): void {
  confirmOpen.value = false;
  confirmVocabulary.value = null;
}

async function confirmRemove(): Promise<void> {
  const target = confirmVocabulary.value;
  confirmOpen.value = false;
  confirmVocabulary.value = null;
  if (!target) return;
  try {
    await deleteExternalVocabulary(target.name);
    notice.value = `External vocabulary ${target.name} was removed.`;
    actionError.value = '';
    await load();
  } catch (error) {
    actionError.value = writeErrorMessage(error);
  }
}

async function download(vocabulary: ExternalVocabulary): Promise<void> {
  try {
    await saveDownload(
      downloadExternalVocabularyContent(vocabulary.name),
      `${vocabulary.name}.ttl`,
    );
    actionError.value = '';
  } catch (error) {
    actionError.value = problemDetailMessage(error);
  }
}

onMounted(() => {
  const flash = consumeFlash();
  if (flash.notice) notice.value = flash.notice;
  void load();
});
</script>

<template>
  <section>
    <div class="mb-4 flex flex-wrap items-center justify-between gap-2">
      <h1 class="text-xl font-semibold">External vocabularies</h1>
      <div class="flex items-center gap-2">
        <Button
          label="External vocabulary search"
          class="rounded border border-gray-400 px-3 py-2 text-sm hover:bg-gray-100"
          @click="router.push('/external-vocabularies/search')"
        />
        <Button
          v-if="isAdmin"
          label="Register external vocabulary +"
          class="rounded bg-blue-700 px-3 py-2 text-sm text-white hover:bg-blue-800"
          @click="router.push('/external-vocabularies/new')"
        />
      </div>
    </div>

    <NoticeMessage v-if="notice" :message="notice" />
    <ProblemAlert v-if="loadError" :message="loadError" />
    <ProblemAlert v-if="actionError" :message="actionError" />

    <p v-if="loading" class="my-4">Loading...</p>

    <template v-else>
      <p v-if="!loadError && items.length === 0" class="my-4">No external vocabularies found.</p>
      <table v-if="items.length > 0" class="w-full border-collapse border border-gray-300 bg-white">
        <thead>
          <tr class="border-b border-gray-300 bg-gray-100">
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Name</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Namespace URI</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Alias URIs</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Description</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Created by</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Date created</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="vocabulary in items" :key="vocabulary.name" class="border-b border-gray-200">
            <td class="px-3 py-2 text-sm">{{ vocabulary.name }}</td>
            <td class="px-3 py-2 text-sm">{{ vocabulary.namespaceUri }}</td>
            <td class="px-3 py-2 text-sm">{{ (vocabulary.aliasUris ?? []).join(', ') }}</td>
            <td class="px-3 py-2 text-sm">{{ vocabulary.description }}</td>
            <td class="px-3 py-2 text-sm">{{ vocabulary.createdBy }}</td>
            <td class="px-3 py-2 text-sm">{{ formatDateTime(vocabulary.creationDate) }}</td>
            <td class="px-3 py-2 text-sm">
              <!-- D210: every user with a role sees 'Download' per row; an admin also
                   sees 'Remove'. Direct buttons, not a menu, so the row shows them. -->
              <div class="flex gap-2">
                <button
                  type="button"
                  class="rounded border border-gray-400 px-2 py-1 text-sm hover:bg-gray-100"
                  @click="download(vocabulary)"
                >
                  Download
                </button>
                <button
                  v-if="isAdmin"
                  type="button"
                  class="rounded border border-gray-400 px-2 py-1 text-sm hover:bg-gray-100"
                  @click="askRemove(vocabulary)"
                >
                  Remove
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
      <PagerControls
        :page="page"
        :total-pages="totalPages"
        :total="total"
        @previous="previousPage"
        @next="nextPage"
      />
    </template>

    <ConfirmDialog
      :open="confirmOpen"
      title="Remove external vocabulary"
      :text="confirmText"
      @confirm="confirmRemove"
      @cancel="cancelRemove"
    />
  </section>
</template>
