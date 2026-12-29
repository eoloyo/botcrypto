import { createRouter, createWebHistory } from 'vue-router'
import { getToken, hasRole, isAdmin, login } from './auth'
import VocabularyList from './views/VocabularyList.vue'
import VocabularyDetails from './views/VocabularyDetails.vue'
import VocabularyCreate from './views/VocabularyCreate.vue'
import VersionCreate from './views/VersionCreate.vue'
import ExternalList from './views/ExternalList.vue'
import ExternalCreate from './views/ExternalCreate.vue'
import AuthCallback from './views/AuthCallback.vue'
import Forbidden from './views/Forbidden.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/vocabularies' },
    { path: '/vocabularies', component: VocabularyList, meta: { title: 'Vocabularies' } },
    { path: '/vocabularies/new', component: VocabularyCreate, meta: { title: 'New vocabulary', admin: true } },
    { path: '/vocabularies/:name', component: VocabularyDetails, meta: { title: 'Vocabulary details' } },
    {
      path: '/vocabularies/:name/versions/new',
      component: VersionCreate,
      meta: { title: 'New version', admin: true }
    },
    {
      path: '/vocabularies/:name/versions/:version',
      component: VocabularyDetails,
      meta: { title: 'Vocabulary details' }
    },
    { path: '/external-vocabularies', component: ExternalList, meta: { title: 'External vocabularies' } },
    {
      path: '/external-vocabularies/new',
      component: ExternalCreate,
      meta: { title: 'Register external vocabulary', admin: true }
    },
    { path: '/auth/callback', component: AuthCallback },
    { path: '/forbidden', component: Forbidden, meta: { title: 'Not authorized' } },
    { path: '/:pathMatch(.*)*', redirect: '/vocabularies' }
  ]
})

router.beforeEach(async (to) => {
  if (to.path === '/auth/callback') return true
  // A user without a token is sent to the Keycloak login page (D18).
  if (!getToken()) {
    await login()
    return false
  }
  // The forbidden screen itself must not redirect to itself, or a user with
  // neither role would loop forever (D16, D18).
  if (to.path === '/forbidden') return true
  if (!hasRole()) return { path: '/forbidden' }
  // D18: opening the URL of the create or update form without the admin role
  // shows 'You are not authorized to perform this action.'.
  if (to.meta.admin && !isAdmin()) return { path: '/forbidden' }
  return true
})
