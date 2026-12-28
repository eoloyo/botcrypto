import { createRouter, createWebHistory } from 'vue-router';
import VocabularyListView from './views/VocabularyListView.vue';
import VocabularyDetailsView from './views/VocabularyDetailsView.vue';
import VocabularyCreateView from './views/VocabularyCreateView.vue';
import VocabularyVersionCreateView from './views/VocabularyVersionCreateView.vue';
import ExternalVocabularyListView from './views/ExternalVocabularyListView.vue';
import ExternalVocabularyCreateView from './views/ExternalVocabularyCreateView.vue';
import CallbackView from './views/CallbackView.vue';

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/vocabularies' },
    { path: '/vocabularies', name: 'vocabularies', component: VocabularyListView },
    { path: '/vocabularies/new', name: 'vocabulary-create', component: VocabularyCreateView },
    { path: '/vocabularies/:name', name: 'vocabulary-details', component: VocabularyDetailsView },
    {
      path: '/vocabularies/:name/versions/new',
      name: 'version-create',
      component: VocabularyVersionCreateView,
    },
    {
      path: '/vocabularies/:name/versions/:version',
      name: 'version-details',
      component: VocabularyDetailsView,
    },
    {
      path: '/external-vocabularies',
      name: 'external-vocabularies',
      component: ExternalVocabularyListView,
    },
    {
      path: '/external-vocabularies/new',
      name: 'external-vocabulary-create',
      component: ExternalVocabularyCreateView,
    },
    { path: '/auth/callback', name: 'callback', component: CallbackView },
    { path: '/:pathMatch(.*)*', redirect: '/vocabularies' },
  ],
});

export default router;
