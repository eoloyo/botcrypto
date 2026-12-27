<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRouter } from "vue-router";
import Button from "primevue/button";
import ActionsMenu, { type ActionItem } from "../components/ActionsMenu.vue";
import ConfirmDialog from "../components/ConfirmDialog.vue";
import { apiFetch, downloadFile, errorText } from "../api";
import { isAdmin } from "../auth";
import { utcDate } from "../format";
import { inform } from "../notification";
import type { ExternalVocabulary, Page } from "../types";

const router = useRouter();
const admin = isAdmin();
const items = ref<ExternalVocabulary[]>([]);
const loading = ref(false);
const errorMessage = ref("");
const page = ref(1);
const totalPages = ref(0);
const total = ref(0);
const selected = ref<ExternalVocabulary>();
const dialogOpen = ref(false);
const dialogText = computed(() =>
  selected.value ? `Do you want to remove '${selected.value.name}'?` : "",
);

async function load(): Promise<void> {
  loading.value = true;
  errorMessage.value = "";
  try {
    const result = await apiFetch<Page<ExternalVocabulary>>(
      `/v1/external-vocabularies?page=${page.value}&pageSize=20`,
    );
    items.value = result.items;
    totalPages.value = result.totalPages;
    total.value = result.total;
  } catch (error) {
    items.value = [];
    errorMessage.value = `The external vocabulary list could not be loaded. ${errorText(error)}`;
  } finally {
    loading.value = false;
  }
}

function menuItems(): ActionItem[] {
  const result = [{ label: "Download", value: "download" }];
  if (admin) result.push({ label: "Remove", value: "remove" });
  return result;
}

async function action(
  external: ExternalVocabulary,
  value: string,
): Promise<void> {
  errorMessage.value = "";
  if (value === "remove") {
    selected.value = external;
    dialogOpen.value = true;
    return;
  }
  try {
    await downloadFile(
      `/v1/external-vocabularies/${external.name}/content`,
      `${external.name}.ttl`,
    );
  } catch (error) {
    errorMessage.value = errorText(error);
  }
}

async function confirmRemove(): Promise<void> {
  const external = selected.value;
  if (!external) return;
  dialogOpen.value = false;
  try {
    await apiFetch<void>(`/v1/external-vocabularies/${external.name}`, {
      method: "DELETE",
    });
    inform(`External vocabulary ${external.name} was removed.`);
    await load();
  } catch (error) {
    errorMessage.value = errorText(error);
  }
}

onMounted(load);
</script>

<template>
  <h1>External vocabularies</h1>
  <Button
    v-if="admin"
    label="Register external vocabulary +"
    type="button"
    @click="router.push('/external-vocabularies/new')"
  />
  <p v-if="errorMessage" role="alert">{{ errorMessage }}</p>
  <p v-if="loading" role="status">Loading external vocabularies.</p>
  <p v-else-if="!errorMessage && items.length === 0">
    No external vocabularies found.
  </p>
  <table v-if="items.length">
    <thead>
      <tr>
        <th scope="col">Name</th>
        <th scope="col">Namespace URI</th>
        <th scope="col">Alias URIs</th>
        <th scope="col">Description</th>
        <th scope="col">Created by</th>
        <th scope="col">Date created</th>
        <th scope="col">Actions</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="external in items" :key="external.name">
        <td>{{ external.name }}</td>
        <td>{{ external.namespaceUri }}</td>
        <td>{{ external.aliasUris.join(", ") }}</td>
        <td>{{ external.description }}</td>
        <td>{{ external.createdBy }}</td>
        <td>{{ utcDate(external.creationDate) }}</td>
        <td>
          <ActionsMenu
            :label="`Actions for ${external.name}`"
            :items="menuItems()"
            @select="action(external, $event)"
          />
        </td>
      </tr>
    </tbody>
  </table>
  <div v-if="total > 0" class="pagination">
    <button
      type="button"
      :disabled="page <= 1"
      @click="
        page--;
        load();
      "
    >
      Previous page
    </button>
    <span>Page {{ page }} of {{ totalPages }}</span>
    <button
      type="button"
      :disabled="page >= totalPages"
      @click="
        page++;
        load();
      "
    >
      Next page
    </button>
  </div>
  <ConfirmDialog
    :open="dialogOpen"
    title="Remove external vocabulary"
    :text="dialogText"
    @confirm="confirmRemove"
    @cancel="dialogOpen = false"
  />
</template>
