<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import Button from 'primevue/button';
import {
  downloadVocabularyContent,
  getVocabularies,
  updateVocabularyStatus,
} from '@/api/endpoints';
import type { Vocabulary, VocabularyStatus } from '@/api/types';
import { isAdmin } from '@/auth';
import ActionsMenu from '@/components/ActionsMenu.vue';
import ConfirmDialog from '@/components/ConfirmDialog.vue';
import DeprecationIcon from '@/components/DeprecationIcon.vue';
import NoticeMessage from '@/components/NoticeMessage.vue';
import PagerControls from '@/components/PagerControls.vue';
import ProblemAlert from '@/components/ProblemAlert.vue';
import SortHeader from '@/components/SortHeader.vue';
import StatusBadge from '@/components/StatusBadge.vue';
import { saveDownload } from '@/utils/download';
import {
  LIST_LOAD_ERROR_TEXT,
  errorMessage,
  problemDetailMessage,
  statusChangeErrorMessage,
} from '@/utils/errorTexts';
import { formatDateTime, statusLabel } from '@/utils/format';

// The vocabulary list (route /vocabularies, D31, D34). Server-side paging with 20
// rows per page, sortable columns Name, Status, Date created, Last updated (D23,
// D50, D163) and the columns of D100/D159.

const PAGE_SIZE = 20;

const router = useRouter();

const items = ref<Vocabulary[]>([]);
const page = ref(1);
const totalPages = ref(0);
const total = ref(0);
const loading = ref(false);
const loadError = ref('');
const notice = ref('');
const actionError = ref('');
const statusError = ref('');

const filters = reactive({ name: '', status: '', createdOn: '' });
const sort = reactive<{ key: string; direction: 'asc' | 'desc' }>({
  key: 'name',
  direction: 'asc',
});

const sortParam = computed(() => (sort.direction === 'desc' ? `-${sort.key}` : sort.key));

async function load(): Promise<void> {
  loading.value = true;
  loadError.value = '';
  try {
    const response = await getVocabularies({
      name: filters.name || undefined,
      status: (filters.status || undefined) as VocabularyStatus | undefined,
      creationDate: filters.createdOn || undefined,
      sort: sortParam.value,
      page: page.value,
      pageSize: PAGE_SIZE,
    });
    items.value = response.items;
    page.value = response.page;
    totalPages.value = response.totalPages;
    total.value = response.total;
  } catch (error) {
    loadError.value = errorMessage(error, LIST_LOAD_ERROR_TEXT);
  } finally {
    loading.value = false;
  }
}

function applyFilters(): void {
  page.value = 1;
  void load();
}

// D50: a click on a column that is not the active sort sorts it ascending; a click
// on the active sort column reverses its order.
function toggleSort(key: string): void {
  if (sort.key === key) {
    sort.direction = sort.direction === 'asc' ? 'desc' : 'asc';
  } else {
    sort.key = key;
    sort.direction = 'asc';
  }
  page.value = 1;
  void load();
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

// Status change (D60, D72) with the confirmation dialog of D209.
const confirmOpen = ref(false);
const confirmVocabulary = ref<Vocabulary | null>(null);

const confirmText = computed(() => {
  const vocabulary = confirmVocabulary.value;
  if (!vocabulary) return '';
  return vocabulary.status === 'ACTIVE'
    ? `Do you want to deprecate '${vocabulary.name}'?`
    : `Do you want to activate '${vocabulary.name}'?`;
});

function askStatusChange(vocabulary: Vocabulary): void {
  statusError.value = '';
  confirmVocabulary.value = vocabulary;
  confirmOpen.value = true;
}

function cancelStatusChange(): void {
  confirmOpen.value = false;
  confirmVocabulary.value = null;
}

async function confirmStatusChange(): Promise<void> {
  const vocabulary = confirmVocabulary.value;
  confirmOpen.value = false;
  confirmVocabulary.value = null;
  if (!vocabulary) return;
  // The UI status-change action offers only the other status (D4).
  const newStatus: VocabularyStatus = vocabulary.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE';
  try {
    await updateVocabularyStatus(vocabulary.name, newStatus);
    notice.value = `Status of ${vocabulary.name} changed to ${statusLabel(newStatus)}.`;
    statusError.value = '';
    await load();
  } catch (error) {
    statusError.value = statusChangeErrorMessage(error);
  }
}

async function downloadLatest(vocabulary: Vocabulary): Promise<void> {
  try {
    await saveDownload(downloadVocabularyContent(vocabulary.name), `${vocabulary.name}.ttl`);
    actionError.value = '';
  } catch (error) {
    actionError.value = problemDetailMessage(error);
  }
}

function rowActions(vocabulary: Vocabulary): { label: string; action: () => void }[] {
  const name = encodeURIComponent(vocabulary.name);
  const actions = [
    {
      label: 'View vocabulary details',
      action: () => void router.push(`/vocabularies/${name}`),
    },
    { label: 'History', action: () => void router.push(`/vocabularies/${name}`) },
    { label: 'Download vocabulary', action: () => void downloadLatest(vocabulary) },
  ];
  // D18: a user without GA_VOCABULARY_ADMIN does not see the write actions.
  if (isAdmin.value) {
    actions.push({
      label: 'Update',
      action: () => void router.push(`/vocabularies/${name}/versions/new`),
    });
    actions.push({
      label: vocabulary.status === 'ACTIVE' ? 'Deprecate' : 'Activate',
      action: () => askStatusChange(vocabulary),
    });
  }
  return actions;
}

onMounted(() => {
  void load();
});
</script>

<template>
  <section>
    <div class="mb-4 flex flex-wrap items-center justify-between gap-2">
      <h1 class="text-xl font-semibold">Vocabularies</h1>
      <div class="flex items-center gap-2">
        <Button
          label="Vocabulary search"
          class="rounded border border-gray-400 px-3 py-2 text-sm hover:bg-gray-100"
          @click="router.push('/vocabularies/search')"
        />
        <Button
          v-if="isAdmin"
          label="New Vocabulary +"
          class="rounded bg-blue-700 px-3 py-2 text-sm text-white hover:bg-blue-800"
          @click="router.push('/vocabularies/new')"
        />
      </div>
    </div>

    <form class="mb-4 flex flex-wrap items-end gap-4" @submit.prevent="applyFilters">
      <div>
        <label for="filter-name" class="mb-1 block text-sm font-medium">Name contains</label>
        <input
          id="filter-name"
          v-model="filters.name"
          type="text"
          class="w-64 rounded border border-gray-400 px-2 py-1"
          @change="applyFilters"
        />
      </div>
      <div>
        <label for="filter-status" class="mb-1 block text-sm font-medium">
          Vocabulary status
        </label>
        <select
          id="filter-status"
          v-model="filters.status"
          class="rounded border border-gray-400 px-2 py-1"
          @change="applyFilters"
        >
          <option value="">All statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="DEPRECATED">Deprecated</option>
        </select>
      </div>
      <div>
        <label for="filter-created" class="mb-1 block text-sm font-medium">Created on</label>
        <input
          id="filter-created"
          v-model="filters.createdOn"
          type="date"
          class="rounded border border-gray-400 px-2 py-1"
          @change="applyFilters"
        />
      </div>
      <Button
        type="submit"
        label="Apply filters"
        class="rounded bg-blue-700 px-3 py-2 text-sm text-white hover:bg-blue-800"
      />
    </form>

    <NoticeMessage v-if="notice" :message="notice" />
    <ProblemAlert v-if="loadError" :message="loadError" />
    <ProblemAlert v-if="statusError" :message="statusError" />
    <ProblemAlert v-if="actionError" :message="actionError" />

    <p v-if="loading" class="my-4">Loading...</p>

    <template v-else>
      <p v-if="!loadError && items.length === 0" class="my-4">No vocabularies found.</p>
      <table v-if="items.length > 0" class="w-full border-collapse border border-gray-300 bg-white">
        <thead>
          <tr class="border-b border-gray-300 bg-gray-100">
            <SortHeader
              label="Name"
              sort-key="name"
              :active-key="sort.key"
              :direction="sort.direction"
              @sort="toggleSort"
            />
            <SortHeader
              label="Status"
              sort-key="status"
              :active-key="sort.key"
              :direction="sort.direction"
              @sort="toggleSort"
            />
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Latest version</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Description</th>
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Creator</th>
            <SortHeader
              label="Date created"
              sort-key="creationDate"
              :active-key="sort.key"
              :direction="sort.direction"
              @sort="toggleSort"
            />
            <SortHeader
              label="Last updated"
              sort-key="lastUpdated"
              :active-key="sort.key"
              :direction="sort.direction"
              @sort="toggleSort"
            />
            <th scope="col" class="px-3 py-2 text-left text-sm font-semibold">Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="vocabulary in items" :key="vocabulary.name" class="border-b border-gray-200">
            <td class="px-3 py-2 text-sm">
              <RouterLink
                :to="`/vocabularies/${encodeURIComponent(vocabulary.name)}`"
                class="text-blue-700 hover:underline"
              >
                {{ vocabulary.name }}
              </RouterLink>
            </td>
            <td class="px-3 py-2 text-sm">
              <StatusBadge :status="vocabulary.status" />
              <DeprecationIcon v-if="vocabulary.status === 'DEPRECATED'" />
            </td>
            <td class="px-3 py-2 text-sm">{{ vocabulary.version }}</td>
            <td class="px-3 py-2 text-sm">{{ vocabulary.description }}</td>
            <td class="px-3 py-2 text-sm">{{ vocabulary.createdBy }}</td>
            <td class="px-3 py-2 text-sm">{{ formatDateTime(vocabulary.creationDate) }}</td>
            <td class="px-3 py-2 text-sm">{{ formatDateTime(vocabulary.lastUpdateDate) }}</td>
            <td class="px-3 py-2 text-sm">
              <ActionsMenu :label="vocabulary.name" :items="rowActions(vocabulary)" />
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
      title="Update vocabulary status"
      :text="confirmText"
      @confirm="confirmStatusChange"
      @cancel="cancelStatusChange"
    />
  </section>
</template>
