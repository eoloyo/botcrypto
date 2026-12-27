<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { useRouter } from "vue-router";
import Button from "primevue/button";
import InputText from "primevue/inputtext";
import Select from "primevue/select";
import ActionsMenu, { type ActionItem } from "../components/ActionsMenu.vue";
import ConfirmDialog from "../components/ConfirmDialog.vue";
import { apiFetch, downloadFile, errorText, ApiError, jsonBody } from "../api";
import { isAdmin } from "../auth";
import { statusLabel, utcDate } from "../format";
import { inform } from "../notification";
import type { Page, Status, Vocabulary } from "../types";

const router = useRouter();
const items = ref<Vocabulary[]>([]);
const loading = ref(false);
const loadError = ref("");
const actionError = ref("");
const page = ref(1);
const totalPages = ref(0);
const total = ref(0);
const sort = ref("name");
const filters = reactive({ name: "", status: "", creationDate: "" });
const statusOptions = [
  { label: "All statuses", value: "" },
  { label: "Active", value: "ACTIVE" },
  { label: "Deprecated", value: "DEPRECATED" },
];
const selected = ref<Vocabulary>();
const pendingStatus = ref<Status>("DEPRECATED");
const dialogOpen = ref(false);
const admin = isAdmin();
const warning = "This vocabulary is deprecated. Its use is discouraged.";
const dialogText = computed(() =>
  selected.value
    ? `Do you want to ${pendingStatus.value === "DEPRECATED" ? "deprecate" : "activate"} '${selected.value.name}'?`
    : "",
);

async function load(): Promise<void> {
  loading.value = true;
  loadError.value = "";
  actionError.value = "";
  const parameters = new URLSearchParams({
    page: String(page.value),
    pageSize: "20",
    sort: sort.value,
  });
  if (filters.name) parameters.set("name", filters.name);
  if (filters.status) parameters.set("status", filters.status);
  if (filters.creationDate)
    parameters.set("creationDate", filters.creationDate);
  try {
    const result = await apiFetch<Page<Vocabulary>>(
      `/v1/vocabularies?${parameters}`,
    );
    items.value = result.items;
    totalPages.value = result.totalPages;
    total.value = result.total;
  } catch (error) {
    items.value = [];
    loadError.value =
      error instanceof ApiError && error.status === 403
        ? errorText(error)
        : `The vocabulary list could not be loaded. ${errorText(error)}`;
  } finally {
    loading.value = false;
  }
}

function applyFilters(): void {
  page.value = 1;
  void load();
}

function sortBy(field: string): void {
  if (sort.value === field) {
    sort.value = `-${field}`;
  } else if (sort.value === `-${field}`) {
    sort.value = field;
  } else {
    sort.value = field;
  }
  page.value = 1;
  void load();
}

function ariaSort(field: string): "none" | "ascending" | "descending" {
  if (sort.value === field) return "ascending";
  if (sort.value === `-${field}`) return "descending";
  return "none";
}

function sortMark(field: string): string {
  if (sort.value === field) return "↑";
  if (sort.value === `-${field}`) return "↓";
  return "";
}

function menuItems(vocabulary: Vocabulary): ActionItem[] {
  const result: ActionItem[] = [
    { label: "View vocabulary details", value: "view" },
    { label: "History", value: "history" },
    { label: "Download vocabulary", value: "download" },
  ];
  if (admin) {
    result.push({ label: "Update", value: "update" });
    result.push({
      label: vocabulary.status === "ACTIVE" ? "Deprecate" : "Activate",
      value: "status",
    });
  }
  return result;
}

async function action(vocabulary: Vocabulary, value: string): Promise<void> {
  actionError.value = "";
  if (value === "view" || value === "history") {
    await router.push(`/vocabularies/${vocabulary.name}`);
  } else if (value === "update") {
    await router.push(`/vocabularies/${vocabulary.name}/versions/new`);
  } else if (value === "download") {
    try {
      await downloadFile(
        `/v1/content/${vocabulary.name}`,
        `${vocabulary.name}.ttl`,
      );
    } catch (error) {
      actionError.value = errorText(error);
    }
  } else if (value === "status") {
    selected.value = vocabulary;
    pendingStatus.value =
      vocabulary.status === "ACTIVE" ? "DEPRECATED" : "ACTIVE";
    dialogOpen.value = true;
  }
}

async function confirmStatus(): Promise<void> {
  const vocabulary = selected.value;
  if (!vocabulary) return;
  dialogOpen.value = false;
  try {
    await apiFetch<Vocabulary>(`/v1/vocabularies/${vocabulary.name}`, {
      method: "PATCH",
      body: jsonBody({ status: pendingStatus.value }),
    });
    inform(
      `Status of ${vocabulary.name} changed to ${statusLabel(pendingStatus.value)}.`,
    );
    await load();
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      actionError.value = `Vocabulary not found. The status was not changed. ${error.detail}`;
    } else if (
      error instanceof ApiError &&
      (error.status === 500 || error.status === 503)
    ) {
      actionError.value = `The vocabulary status could not be updated. ${errorText(error)}`;
    } else {
      actionError.value = errorText(error);
    }
  }
}

function previous(): void {
  if (page.value > 1) {
    page.value--;
    void load();
  }
}

function next(): void {
  if (page.value < totalPages.value) {
    page.value++;
    void load();
  }
}

onMounted(load);
</script>

<template>
  <h1>Vocabulary list</h1>
  <Button
    v-if="admin"
    label="New Vocabulary +"
    type="button"
    @click="router.push('/vocabularies/new')"
  />
  <form aria-label="Vocabulary filters" @submit.prevent="applyFilters">
    <div class="field">
      <label for="filter-name">Name contains</label>
      <InputText id="filter-name" v-model="filters.name" />
    </div>
    <div class="field">
      <label for="filter-status">Vocabulary status</label>
      <Select
        id="filter-status"
        v-model="filters.status"
        aria-label="Vocabulary status"
        :options="statusOptions"
        option-label="label"
        option-value="value"
      />
    </div>
    <div class="field">
      <label for="filter-created">Created on</label>
      <input id="filter-created" v-model="filters.creationDate" type="date" />
    </div>
    <Button label="Apply filters" type="submit" />
  </form>
  <p v-if="loadError" role="alert">{{ loadError }}</p>
  <p v-if="actionError" role="alert">{{ actionError }}</p>
  <p v-if="loading" role="status">Loading vocabularies.</p>
  <p v-else-if="!loadError && items.length === 0">No vocabularies found.</p>
  <table v-if="items.length">
    <thead>
      <tr>
        <th scope="col" :aria-sort="ariaSort('name')">
          <button type="button" @click="sortBy('name')">
            Name <span aria-hidden="true">{{ sortMark("name") }}</span>
          </button>
        </th>
        <th scope="col" :aria-sort="ariaSort('status')">
          <button type="button" @click="sortBy('status')">
            Status <span aria-hidden="true">{{ sortMark("status") }}</span>
          </button>
        </th>
        <th scope="col">Latest version</th>
        <th scope="col">Description</th>
        <th scope="col">Creator</th>
        <th scope="col" :aria-sort="ariaSort('creationDate')">
          <button type="button" @click="sortBy('creationDate')">
            Date created
            <span aria-hidden="true">{{ sortMark("creationDate") }}</span>
          </button>
        </th>
        <th scope="col" :aria-sort="ariaSort('lastUpdated')">
          <button type="button" @click="sortBy('lastUpdated')">
            Last updated
            <span aria-hidden="true">{{ sortMark("lastUpdated") }}</span>
          </button>
        </th>
        <th scope="col">Actions</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="vocabulary in items" :key="vocabulary.name">
        <td>{{ vocabulary.name }}</td>
        <td>
          {{ statusLabel(vocabulary.status) }}
          <span
            v-if="vocabulary.status === 'DEPRECATED'"
            role="img"
            class="warning-icon"
            :aria-label="warning"
            :title="warning"
            >!</span
          >
        </td>
        <td>{{ vocabulary.version }}</td>
        <td>{{ vocabulary.description }}</td>
        <td>{{ vocabulary.createdBy }}</td>
        <td>{{ utcDate(vocabulary.creationDate) }}</td>
        <td>{{ utcDate(vocabulary.lastUpdateDate) }}</td>
        <td>
          <ActionsMenu
            :label="`Actions for ${vocabulary.name}`"
            :items="menuItems(vocabulary)"
            @select="action(vocabulary, $event)"
          />
        </td>
      </tr>
    </tbody>
  </table>
  <div v-if="total > 0" class="pagination">
    <button type="button" :disabled="page <= 1" @click="previous">
      Previous page
    </button>
    <span>Page {{ page }} of {{ totalPages }}</span>
    <button type="button" :disabled="page >= totalPages" @click="next">
      Next page
    </button>
  </div>
  <ConfirmDialog
    :open="dialogOpen"
    title="Update vocabulary status"
    :text="dialogText"
    @confirm="confirmStatus"
    @cancel="dialogOpen = false"
  />
</template>
