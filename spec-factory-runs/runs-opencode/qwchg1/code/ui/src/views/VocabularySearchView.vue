<script setup lang="ts">
import { reactive, ref } from 'vue';
import Button from 'primevue/button';
import {
  downloadVocabularyContent,
  downloadVocabularyVersionContent,
  searchVocabularies,
} from '@/api/endpoints';
import type { VocabularySearchItem, VocabularySearchItemRequest } from '@/api/types';
import ActionsMenu from '@/components/ActionsMenu.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import StatusBadge from '@/components/StatusBadge.vue';
import { saveDownload } from '@/utils/download';
import { problemDetailMessage } from '@/utils/errorTexts';

// The internal vocabulary search (route /vocabularies/search): a read-only batch
// lookup of vocabulary or version metadata by name and optional version (D16, D38).
// The form texts are not fixed by a decision; see UI-NOTES.md (D177).

interface SearchRow {
  name: string;
  version: string;
}

const rows = reactive<SearchRow[]>([{ name: '', version: '' }]);
const results = ref<VocabularySearchItem[] | null>(null);
const searched = ref(false);
const errorMessage = ref('');
const submitting = ref(false);

function addRow(): void {
  rows.push({ name: '', version: '' });
}

function removeRow(index: number): void {
  if (rows.length > 1) rows.splice(index, 1);
}

async function onSubmit(): Promise<void> {
  errorMessage.value = '';
  const items: VocabularySearchItemRequest[] = [];
  for (const row of rows) {
    const name = row.name.trim();
    if (!name) continue;
    const item: VocabularySearchItemRequest = { name };
    const version = row.version.trim();
    if (version) item.version = Number(version);
    items.push(item);
  }
  if (items.length === 0) {
    errorMessage.value = 'Enter at least one vocabulary name.';
    results.value = null;
    searched.value = false;
    return;
  }
  submitting.value = true;
  try {
    const response = await searchVocabularies(items);
    results.value = response.items;
    searched.value = true;
  } catch (error) {
    results.value = null;
    searched.value = false;
    errorMessage.value = problemDetailMessage(error);
  } finally {
    submitting.value = false;
  }
}

function resultRoute(item: VocabularySearchItem): string {
  // The href of a search result is a UI route of this application (D184).
  return item.href;
}

async function downloadResult(item: VocabularySearchItem): Promise<void> {
  try {
    if (item.latest) {
      await saveDownload(downloadVocabularyContent(item.name), `${item.name}.ttl`);
    } else {
      await saveDownload(
        downloadVocabularyVersionContent(item.name, item.version),
        `${item.name}-v${item.version}.ttl`,
      );
    }
    errorMessage.value = '';
  } catch (error) {
    errorMessage.value = problemDetailMessage(error);
  }
}

function resultActions(item: VocabularySearchItem): { label: string; action: () => void }[] {
  return [{ label: 'Download', action: () => void downloadResult(item) }];
}
</script>

<template>
  <section class="max-w-3xl">
    <h1 class="mb-4 text-xl font-semibold">Vocabulary search</h1>
    <p class="mb-4">
      <RouterLink to="/vocabularies" class="text-blue-700 hover:underline">
        Back to vocabulary list
      </RouterLink>
    </p>

    <form novalidate @submit.prevent="onSubmit">
      <ProblemAlert v-if="errorMessage" :message="errorMessage" />
      <div v-for="(row, index) in rows" :key="index" class="mb-2 flex flex-wrap items-end gap-2">
        <div>
          <label :for="`search-name-${index}`" class="mb-1 block text-sm font-medium"> Name </label>
          <input
            :id="`search-name-${index}`"
            v-model="row.name"
            type="text"
            class="w-64 rounded border border-gray-400 px-2 py-1"
          />
        </div>
        <div>
          <label :for="`search-version-${index}`" class="mb-1 block text-sm font-medium">
            Version (optional)
          </label>
          <input
            :id="`search-version-${index}`"
            v-model="row.version"
            type="text"
            inputmode="numeric"
            class="w-32 rounded border border-gray-400 px-2 py-1"
          />
        </div>
        <button
          type="button"
          class="rounded border border-gray-400 px-2 py-1 text-sm hover:bg-gray-100"
          :aria-label="`Remove item ${index + 1}`"
          @click="removeRow(index)"
        >
          Remove item
        </button>
      </div>
      <div class="mb-4 flex gap-2">
        <button
          type="button"
          class="rounded border border-gray-400 px-3 py-1 text-sm hover:bg-gray-100"
          @click="addRow"
        >
          Add item
        </button>
        <Button
          type="submit"
          label="Submit"
          :disabled="submitting"
          class="rounded bg-blue-700 px-4 py-1 text-sm text-white hover:bg-blue-800 disabled:opacity-50"
        />
      </div>
    </form>

    <p v-if="searched && results && results.length === 0" class="my-4">No results found.</p>
    <table
      v-if="results && results.length > 0"
      class="mt-4 w-full border-collapse border border-gray-300 bg-white"
    >
      <thead>
        <tr class="border-b border-gray-300 bg-gray-100">
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Name</th>
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Version</th>
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Status</th>
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Latest</th>
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Actions</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in results" :key="item.href" class="border-b border-gray-200">
          <td class="px-3 py-2 text-sm">
            <RouterLink :to="resultRoute(item)" class="text-blue-700 hover:underline">
              {{ item.name }}
            </RouterLink>
          </td>
          <td class="px-3 py-2 text-sm">{{ item.version }}</td>
          <td class="px-3 py-2 text-sm"><StatusBadge :status="item.status" /></td>
          <td class="px-3 py-2 text-sm">{{ item.latest ? 'Yes' : 'No' }}</td>
          <td class="px-3 py-2 text-sm">
            <ActionsMenu :label="item.name" :items="resultActions(item)" />
          </td>
        </tr>
      </tbody>
    </table>
  </section>
</template>
