import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { defineComponent } from 'vue'

export const Stub = defineComponent({ template: '<div />' })

export async function makeRouter(initial = '/vocabularies'): Promise<Router> {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', redirect: '/vocabularies' },
      { path: '/vocabularies', component: Stub },
      { path: '/vocabularies/new', component: Stub },
      { path: '/vocabularies/:name/versions/new', component: Stub },
      { path: '/vocabularies/:name/versions/:version', component: Stub },
      { path: '/vocabularies/:name', component: Stub },
      { path: '/external-vocabularies', component: Stub },
      { path: '/external-vocabularies/new', component: Stub },
    ],
  })
  await router.push(initial)
  await router.isReady()
  return router
}
