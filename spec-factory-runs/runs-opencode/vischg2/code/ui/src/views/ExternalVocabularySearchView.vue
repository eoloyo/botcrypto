<script setup lang="ts">
import { ref } from 'vue';
import Button from 'primevue/button';
import {
  downloadExternalVocabularyContent,
  searchExternalVocabularies,
  type ExternalSearchBody,
} from '@/api/endpoints';
import type { ExternalVocabulary } from '@/api/types';
import ActionsMenu from '@/components/ActionsMenu.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import { saveDownload } from '@/utils/download';
import { problemDetailMessage } from '@/utils/errorTexts';

// The external vocabulary search (route /external-vocabularies/search): a read-only
// lookup of external vocabularies by namespace or alias URI (D16, D38). The body
// matches exactly one oneOf branch of the contract. The form texts are not fixed by
// a decision; see UI-NOTES.md (D177).

type Mode = 'namespaceUri' | 'aliasUri' | 'namespaceUris' | 'aliasUris' | 'both';

const mode = ref<Mode>('namespaceUri');
const singleValue = ref('');
const namespaceUrisText = ref('');
const aliasUrisText = ref('');

const results = ref<ExternalVocabulary[] | null>(null);
const searched = ref(false);
const errorMessage = ref('');
const submitting = ref(false);

function lines(text: string): string[] {
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line.length > 0);
}

function buildBody(): ExternalSearchBody | null {
  if (mode.value === 'namespaceUri') {
    const value = singleValue.value.trim();
    if (!value) {
      errorMessage.value = 'Namespace URI is required.';
      return null;
    }
    return { namespaceUri: value };
  }
  if (mode.value === 'aliasUri') {
    const value = singleValue.value.trim();
    if (!value) {
      errorMessage.value = 'Alias URI is required.';
      return null;
    }
    return { aliasUri: value };
  }
  if (mode.value === 'namespaceUris') {
    const uris = lines(namespaceUrisText.value);
    if (uris.length === 0) {
      errorMessage.value = 'Enter at least one namespace URI.';
      return null;
    }
    return { namespaceUris: uris };
  }
  if (mode.value === 'aliasUris') {
    const uris = lines(aliasUrisText.value);
    if (uris.length === 0) {
      errorMessage.value = 'Enter at least one alias URI.';
      return null;
    }
    return { aliasUris: uris };
  }
  const namespaceUris = lines(namespaceUrisText.value);
  const aliasUris = lines(aliasUrisText.value);
  if (namespaceUris.length === 0 && aliasUris.length === 0) {
    errorMessage.value = 'Enter at least one namespace URI or alias URI.';
    return null;
  }
  return { namespaceUris, aliasUris };
}

async function onSubmit(): Promise<void> {
  errorMessage.value = '';
  const body = buildBody();
  if (!body) {
    results.value = null;
    searched.value = false;
    return;
  }
  submitting.value = true;
  try {
    const response = await searchExternalVocabularies(body);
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

async function download(vocabulary: ExternalVocabulary): Promise<void> {
  try {
    await saveDownload(
      downloadExternalVocabularyContent(vocabulary.name),
      `${vocabulary.name}.ttl`,
    );
    errorMessage.value = '';
  } catch (error) {
    errorMessage.value = problemDetailMessage(error);
  }
}

function rowActions(vocabulary: ExternalVocabulary): { label: string; action: () => void }[] {
  return [{ label: 'Download', action: () => void download(vocabulary) }];
}
</script>

<template>
  <section class="max-w-3xl">
    <h1 class="mb-4 text-xl font-semibold">External vocabulary search</h1>
    <p class="mb-4">
      <RouterLink to="/external-vocabularies" class="text-blue-700 hover:underline">
        Back to external vocabularies
      </RouterLink>
    </p>

    <form novalidate @submit.prevent="onSubmit">
      <ProblemAlert v-if="errorMessage" :message="errorMessage" />
      <div class="mb-2">
        <label for="search-mode" class="mb-1 block text-sm font-medium">Search by</label>
        <select id="search-mode" v-model="mode" class="rounded border border-gray-400 px-2 py-1">
          <option value="namespaceUri">Namespace URI</option>
          <option value="aliasUri">Alias URI</option>
          <option value="namespaceUris">Namespace URIs (one per line)</option>
          <option value="aliasUris">Alias URIs (one per line)</option>
          <option value="both">Namespace and alias URIs</option>
        </select>
      </div>
      <div v-if="mode === 'namespaceUri' || mode === 'aliasUri'" class="mb-2">
        <label for="search-single" class="mb-1 block text-sm font-medium">
          {{ mode === 'namespaceUri' ? 'Namespace URI' : 'Alias URI' }}
        </label>
        <input
          id="search-single"
          v-model="singleValue"
          type="text"
          class="w-full rounded border border-gray-400 px-2 py-1"
        />
      </div>
      <div v-if="mode === 'namespaceUris' || mode === 'both'" class="mb-2">
        <label for="search-namespaces" class="mb-1 block text-sm font-medium">
          Namespace URIs (one per line)
        </label>
        <textarea
          id="search-namespaces"
          v-model="namespaceUrisText"
          rows="3"
          class="w-full rounded border border-gray-400 px-2 py-1"
        ></textarea>
      </div>
      <div v-if="mode === 'aliasUris' || mode === 'both'" class="mb-2">
        <label for="search-aliases" class="mb-1 block text-sm font-medium">
          Alias URIs (one per line)
        </label>
        <textarea
          id="search-aliases"
          v-model="aliasUrisText"
          rows="3"
          class="w-full rounded border border-gray-400 px-2 py-1"
        ></textarea>
      </div>
      <div class="mb-4">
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
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Namespace URI</th>
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Alias URIs</th>
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Description</th>
          <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Actions</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in results" :key="item.name" class="border-b border-gray-200">
          <td class="px-3 py-2 text-sm">{{ item.name }}</td>
          <td class="px-3 py-2 text-sm">{{ item.namespaceUri }}</td>
          <td class="px-3 py-2 text-sm">{{ (item.aliasUris ?? []).join(', ') }}</td>
          <td class="px-3 py-2 text-sm">{{ item.description }}</td>
          <td class="px-3 py-2 text-sm">
            <ActionsMenu :label="item.name" :items="rowActions(item)" />
          </td>
        </tr>
      </tbody>
    </table>
  </section>
</template>
