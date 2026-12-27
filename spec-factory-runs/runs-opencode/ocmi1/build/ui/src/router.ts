import { createRouter, createWebHistory } from "vue-router";
import VocabularyList from "./views/VocabularyList.vue";
import VocabularyDetails from "./views/VocabularyDetails.vue";
import VocabularyCreate from "./views/VocabularyCreate.vue";
import VocabularyUpdate from "./views/VocabularyUpdate.vue";
import ExternalList from "./views/ExternalList.vue";
import ExternalForm from "./views/ExternalForm.vue";

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: "/", redirect: "/vocabularies" },
    { path: "/vocabularies", component: VocabularyList },
    { path: "/vocabularies/new", component: VocabularyCreate },
    { path: "/vocabularies/:name/versions/new", component: VocabularyUpdate },
    {
      path: "/vocabularies/:name/versions/:version",
      component: VocabularyDetails,
    },
    { path: "/vocabularies/:name", component: VocabularyDetails },
    { path: "/external-vocabularies", component: ExternalList },
    { path: "/external-vocabularies/new", component: ExternalForm },
  ],
});
