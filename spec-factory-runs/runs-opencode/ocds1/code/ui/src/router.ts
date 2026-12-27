import { createRouter, createWebHistory } from 'vue-router'
import ExternalVocabularyFormView from './views/ExternalVocabularyFormView.vue'
import ExternalVocabularyListView from './views/ExternalVocabularyListView.vue'
import VocabularyDetailsView from './views/VocabularyDetailsView.vue'
import VocabularyFormView from './views/VocabularyFormView.vue'
import VocabularyListView from './views/VocabularyListView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/vocabularies' },
    { path: '/vocabularies', name: 'vocabularies', component: VocabularyListView },
    {
      path: '/vocabularies/new',
      name: 'vocabulary-create',
      component: VocabularyFormView,
      props: { mode: 'create' },
    },
    {
      path: '/vocabularies/:name/versions/new',
      name: 'version-create',
      component: VocabularyFormView,
      props: (route) => ({ mode: 'version', vocabularyName: String(route.params.name) }),
    },
    {
      path: '/vocabularies/:name/versions/:version',
      name: 'vocabulary-details-version',
      component: VocabularyDetailsView,
    },
    { path: '/vocabularies/:name', name: 'vocabulary-details', component: VocabularyDetailsView },
    {
      path: '/external-vocabularies',
      name: 'external-vocabularies',
      component: ExternalVocabularyListView,
    },
    {
      path: '/external-vocabularies/new',
      name: 'external-vocabulary-create',
      component: ExternalVocabularyFormView,
    },
    { path: '/:pathMatch(.*)*', redirect: '/vocabularies' },
  ],
  scrollBehavior() {
    return { top: 0 }
  },
})

export default router
