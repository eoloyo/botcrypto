<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import Button from 'primevue/button';
import {
  ApiError,
  downloadVocabularyContent,
  listVocabularies,
  patchVocabularyStatus,
  saveBlob,
  type PageResponse,
  type Vocabulary,
} from '../api';
import { flash, setSuccessFlash } from '../flash';
import { formatUtc } from '../dates';
import { isAdmin } from '../auth';
import { mapProblem, type ProblemView } from '../problems';
import ProblemAlert from '../components/ProblemAlert.vue';
import ValidationReport from '../components/ValidationReport.vue';
import ActionsMenu, { type ActionItem } from '../components/ActionsMenu.vue';
import SortableHeader from '../components/SortableHeader.vue';
import PaginationControls from '../components/PaginationControls.vue';
import ConfirmDialog from '../components/ConfirmDialog.vue';

const router = useRouter();

const nameFilter = ref('');
const statusFilter = ref('');
const createdFilter = ref('');
const sort = ref('name');
const page = ref(1);
const pageSize = 20;
const data = ref<PageResponse<Vocabulary> | null>(null);
const problem = ref<ProblemView | null>(null);
const loading = ref(false);
const dialogVisible = ref(false);
const pendingTarget = ref<Vocabulary | null>(null);

const statusOptions = [
  { label: 'All statuses', value: '' },
  { label: 'Active', value: 'ACTIVE' },
  { label: 'Deprecated', value: 'DEPRECATED' },
];

const DEPRECATION_TEXT = 'This vocabulary is deprecated. Its use is discouraged.';

let requestSeq = 0;

const showSuccess = computed(() => flash.path === '/vocabularies' && flash.success !== '');
const hasItems = computed(() => !!data.value && data.value.items.length > 0);
const showEmpty = computed(() => !!data.value && data.value.total === 0 && !problem.value);

async function load() {
  const seq = ++requestSeq;
  loading.value = true;
  problem.value = null;
  try {
    const result = await listVocabularies({
      name: nameFilter.value.trim() || undefined,
      status: statusFilter.value || undefined,
      creationDate: createdFilter.value || undefined,
      sort: sort.value,
      page: page.value,
      pageSize,
    });
    if (seq !== requestSeq) {
      return;
    }
    data.value = result;
  } catch (error) {
    if (seq !== requestSeq) {
      return;
    }
    if (error instanceof ApiError) {
      problem.value = mapProblem(error.problem, 'list');
    } else {
      problem.value = mapProblem(null, 'list');
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

function applyFilters() {
  page.value = 1;
  void load();
}

function onNameInput() {
  page.value = 1;
  void load();
}

function onSort(value: string) {
  sort.value = value;
  page.value = 1;
  void load();
}

function changePage(delta: number) {
  page.value += delta;
  void load();
}

function actionsFor(row: Vocabulary): ActionItem[] {
  const items: ActionItem[] = [
    { key: 'view', label: 'View vocabulary details' },
    { key: 'history', label: 'History' },
    { key: 'download', label: 'Download vocabulary' },
  ];
  if (isAdmin()) {
    items.push({ key: 'update', label: 'Update' });
    items.push({
      key: row.status === 'ACTIVE' ? 'deprecate' : 'activate',
      label: row.status === 'ACTIVE' ? 'Deprecate' : 'Activate',
    });
  }
  return items;
}

async function onAction(row: Vocabulary, key: string) {
  if (key === 'view' || key === 'history') {
    await router.push(`/vocabularies/${encodeURIComponent(row.name)}`);
    return;
  }
  if (key === 'update') {
    await router.push(`/vocabularies/${encodeURIComponent(row.name)}/versions/new`);
    return;
  }
  if (key === 'download') {
    try {
      const blob = await downloadVocabularyContent(row.name);
      saveBlob(blob, `${row.name}.ttl`);
    } catch (error) {
      problem.value =
        error instanceof ApiError ? mapProblem(error.problem, 'list') : mapProblem(null, 'list');
    }
    return;
  }
  if (key === 'deprecate' || key === 'activate') {
    pendingTarget.value = row;
    dialogVisible.value = true;
  }
}

const dialogText = computed(() => {
  const row = pendingTarget.value;
  if (!row) {
    return '';
  }
  if (row.status === 'ACTIVE') {
    return `Do you want to deprecate '${row.name}'?`;
  }
  return `Do you want to activate '${row.name}'?`;
});

async function confirmStatusChange() {
  const row = pendingTarget.value;
  if (!row) {
    return;
  }
  const newStatus: 'ACTIVE' | 'DEPRECATED' = row.status === 'ACTIVE' ? 'DEPRECATED' : 'ACTIVE';
  dialogVisible.value = false;
  try {
    await patchVocabularyStatus(row.name, newStatus);
    const display = newStatus === 'ACTIVE' ? 'Active' : 'Deprecated';
    await load();
    setSuccessFlash('/vocabularies', `Status of ${row.name} changed to ${display}.`);
  } catch (error) {
    problem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'statusChange')
        : mapProblem(null, 'statusChange');
  }
}

function statusLabel(status: string): string {
  return status === 'ACTIVE' ? 'Active' : 'Deprecated';
}

onMounted(() => {
  void load();
});
</script>

<template>
  <div>
    <div class="flex items-center justify-between mb-4">
      <h1 class="text-2xl font-bold">Vocabularies</h1>
      <Button
        v-if="isAdmin()"
        label="New Vocabulary +"
        class="btn btn-primary"
        type="button"
        @click="router.push('/vocabularies/new')"
      />
    </div>

    <div v-if="showSuccess" role="status" class="status-box mb-4">{{ flash.success }}</div>
    <ProblemAlert v-if="problem && problem.kind !== 'report'" :view="problem" />
    <ValidationReport
      v-if="problem && problem.kind === 'report'"
      :issues="problem.issues ?? []"
      :truncated="problem.truncated"
    />

    <form class="card mb-4 grid gap-4 md:grid-cols-4" @submit.prevent="applyFilters">
      <div>
        <label for="filter-name" class="label">Name contains</label>
        <input
          id="filter-name"
          v-model="nameFilter"
          class="input"
          type="text"
          @input="onNameInput"
          @keyup.enter="applyFilters"
        />
      </div>
      <div>
        <label for="filter-status" class="label">Vocabulary status</label>
        <select id="filter-status" v-model="statusFilter" class="input" @change="applyFilters">
          <option v-for="option in statusOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </div>
      <div>
        <label for="filter-created" class="label">Created on</label>
        <input
          id="filter-created"
          v-model="createdFilter"
          class="input"
          type="date"
          @change="applyFilters"
        />
      </div>
      <div class="flex items-end">
        <button type="submit" class="btn">Apply filters</button>
      </div>
    </form>

    <div v-if="showEmpty" class="card">No vocabularies found.</div>

    <div v-if="hasItems" class="card overflow-x-auto">
      <table class="table">
        <thead>
          <tr>
            <SortableHeader label="Name" sort-key="name" :current-sort="sort" @sort="onSort" />
            <SortableHeader label="Status" sort-key="status" :current-sort="sort" @sort="onSort" />
            <th>Latest version</th>
            <th>Description</th>
            <th>Creator</th>
            <SortableHeader
              label="Date created"
              sort-key="creationDate"
              :current-sort="sort"
              @sort="onSort"
            />
            <SortableHeader
              label="Last updated"
              sort-key="lastUpdated"
              :current-sort="sort"
              @sort="onSort"
            />
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in data?.items ?? []" :key="row.name">
            <td>
              <RouterLink :to="`/vocabularies/${encodeURIComponent(row.name)}`">{{
                row.name
              }}</RouterLink>
            </td>
            <td>
              <span
                class="badge"
                :class="row.status === 'ACTIVE' ? 'badge-active' : 'badge-deprecated'"
              >
                {{ statusLabel(row.status) }}
              </span>
              <span
                v-if="row.status === 'DEPRECATED'"
                role="img"
                :aria-label="DEPRECATION_TEXT"
                :title="DEPRECATION_TEXT"
                class="ml-1 text-amber-700"
                >&#9888;</span
              >
            </td>
            <td>{{ row.version }}</td>
            <td>{{ row.description }}</td>
            <td>{{ row.createdBy }}</td>
            <td>{{ formatUtc(row.creationDate) }}</td>
            <td>{{ formatUtc(row.lastUpdateDate) }}</td>
            <td>
              <ActionsMenu
                :button-label="`Actions for ${row.name}`"
                :actions="actionsFor(row)"
                @action="(key) => onAction(row, key)"
              />
            </td>
          </tr>
        </tbody>
      </table>
      <PaginationControls
        v-if="data && data.total > 0"
        :page="data.page"
        :total-pages="data.totalPages"
        @previous="changePage(-1)"
        @next="changePage(1)"
      />
    </div>

    <ConfirmDialog
      :visible="dialogVisible"
      title="Update vocabulary status"
      :text="dialogText"
      @confirm="confirmStatusChange"
      @cancel="dialogVisible = false"
    />
  </div>
</template>
