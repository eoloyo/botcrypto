<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import Button from 'primevue/button';
import {
  ApiError,
  deleteExternalVocabulary,
  downloadExternalVocabularyContent,
  listExternalVocabularies,
  saveBlob,
  type ExternalVocabulary,
  type PageResponse,
} from '../api';
import { isAdmin } from '../auth';
import { flash, setSuccessFlash } from '../flash';
import { formatUtc } from '../dates';
import { mapProblem, type ProblemView } from '../problems';
import ProblemAlert from '../components/ProblemAlert.vue';
import PaginationControls from '../components/PaginationControls.vue';
import ConfirmDialog from '../components/ConfirmDialog.vue';

const router = useRouter();
const data = ref<PageResponse<ExternalVocabulary> | null>(null);
const problem = ref<ProblemView | null>(null);
const page = ref(1);
const pageSize = 20;
const dialogVisible = ref(false);
const pending = ref<ExternalVocabulary | null>(null);

const showSuccess = computed(() => flash.path === '/external-vocabularies' && flash.success !== '');
const showEmpty = computed(() => !!data.value && data.value.total === 0 && !problem.value);

async function load() {
  problem.value = null;
  try {
    data.value = await listExternalVocabularies({ page: page.value, pageSize });
  } catch (error) {
    problem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'externalList')
        : mapProblem(null, 'externalList');
  }
}

function changePage(delta: number) {
  page.value += delta;
  void load();
}

async function download(row: ExternalVocabulary) {
  try {
    const blob = await downloadExternalVocabularyContent(row.name);
    saveBlob(blob, `${row.name}.ttl`);
  } catch (error) {
    problem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'generic')
        : mapProblem(null, 'generic');
  }
}

function askRemove(row: ExternalVocabulary) {
  pending.value = row;
  dialogVisible.value = true;
}

const dialogText = computed(() =>
  pending.value ? `Do you want to remove '${pending.value.name}'?` : '',
);

async function confirmRemove() {
  const row = pending.value;
  dialogVisible.value = false;
  if (!row) {
    return;
  }
  try {
    await deleteExternalVocabulary(row.name);
    await load();
    setSuccessFlash('/external-vocabularies', `External vocabulary ${row.name} was removed.`);
  } catch (error) {
    problem.value =
      error instanceof ApiError
        ? mapProblem(error.problem, 'generic')
        : mapProblem(null, 'generic');
  }
}

onMounted(() => {
  void load();
});
</script>

<template>
  <div>
    <div class="flex items-center justify-between mb-4">
      <h1 class="text-2xl font-bold">External vocabularies</h1>
      <Button
        v-if="isAdmin()"
        label="Register external vocabulary +"
        class="btn btn-primary"
        type="button"
        @click="router.push('/external-vocabularies/new')"
      />
    </div>

    <div v-if="showSuccess" role="status" class="status-box mb-4">{{ flash.success }}</div>
    <ProblemAlert v-if="problem" :view="problem" />

    <div v-if="showEmpty" class="card">No external vocabularies found.</div>

    <div v-if="data && data.items.length > 0" class="card overflow-x-auto">
      <table class="table">
        <thead>
          <tr>
            <th>Name</th>
            <th>Namespace URI</th>
            <th>Alias URIs</th>
            <th>Description</th>
            <th>Created by</th>
            <th>Date created</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in data.items" :key="row.name">
            <td>{{ row.name }}</td>
            <td>{{ row.namespaceUri }}</td>
            <td>{{ (row.aliasUris ?? []).join(', ') }}</td>
            <td>{{ row.description ?? '' }}</td>
            <td>{{ row.createdBy }}</td>
            <td>{{ formatUtc(row.creationDate) }}</td>
            <td class="flex gap-2">
              <Button label="Download" class="btn" type="button" @click="download(row)" />
              <Button
                v-if="isAdmin()"
                label="Remove"
                class="btn btn-danger"
                type="button"
                @click="askRemove(row)"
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
      title="Remove external vocabulary"
      :text="dialogText"
      @confirm="confirmRemove"
      @cancel="dialogVisible = false"
    />
  </div>
</template>
