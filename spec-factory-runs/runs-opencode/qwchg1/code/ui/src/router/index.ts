import { createRouter, createWebHistory, type Router, type RouterHistory } from 'vue-router';
import ExternalVocabularyCreateView from '@/views/ExternalVocabularyCreateView.vue';
import ExternalVocabularyListView from '@/views/ExternalVocabularyListView.vue';
import ExternalVocabularySearchView from '@/views/ExternalVocabularySearchView.vue';
import NotFoundView from '@/views/NotFoundView.vue';
import VocabularyCreateView from '@/views/VocabularyCreateView.vue';
import VocabularyDetailsView from '@/views/VocabularyDetailsView.vue';
import VocabularyListView from '@/views/VocabularyListView.vue';
import VocabularySearchView from '@/views/VocabularySearchView.vue';
import VocabularyVersionCreateView from '@/views/VocabularyVersionCreateView.vue';

// Routes of the screens (D31, D74, D210). 'new' cannot be a vocabulary name because
// names start with an upper-case letter (D37), so the static segments are unambiguous.
export const routes = [
  { path: '/', redirect: '/vocabularies' },
  { path: '/vocabularies', name: 'vocabulary-list', component: VocabularyListView },
  { path: '/vocabularies/new', name: 'vocabulary-create', component: VocabularyCreateView },
  { path: '/vocabularies/search', name: 'vocabulary-search', component: VocabularySearchView },
  {
    path: '/vocabularies/:name',
    name: 'vocabulary-details',
    component: VocabularyDetailsView,
  },
  {
    path: '/vocabularies/:name/versions/new',
    name: 'vocabulary-version-create',
    component: VocabularyVersionCreateView,
  },
  {
    path: '/vocabularies/:name/versions/:version(\\d+)',
    name: 'vocabulary-version',
    component: VocabularyDetailsView,
  },
  {
    path: '/external-vocabularies',
    name: 'external-vocabulary-list',
    component: ExternalVocabularyListView,
  },
  {
    path: '/external-vocabularies/new',
    name: 'external-vocabulary-create',
    component: ExternalVocabularyCreateView,
  },
  {
    path: '/external-vocabularies/search',
    name: 'external-vocabulary-search',
    component: ExternalVocabularySearchView,
  },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundView },
];

export function createAppRouter(history?: RouterHistory): Router {
  return createRouter({
    history: history ?? createWebHistory(),
    routes,
  });
}
