import { mount, type VueWrapper } from '@vue/test-utils';
import type { Component } from 'vue';
import { createMemoryHistory, createRouter, type Router } from 'vue-router';
import PrimeVue from 'primevue/config';
import { ApiError, type Problem, type ProblemIssue } from '@/api/client';
import type {
  CollectionPage,
  ExternalVocabulary,
  Vocabulary,
  VocabularySearchItem,
  VocabularyVersion,
  VocabularyVersionCreated,
} from '@/api/types';
import { routes } from '@/router';

export interface MountedView {
  wrapper: VueWrapper;
  router: Router;
}

/** Mounts a view with a memory router on the given route and PrimeVue unstyled. */
export async function mountView(
  component: Component,
  options: { route?: string } = {},
): Promise<MountedView> {
  const router = createRouter({ history: createMemoryHistory(), routes });
  await router.push(options.route ?? '/');
  await router.isReady();
  const wrapper = mount(component, {
    attachTo: document.body,
    global: {
      plugins: [router, [PrimeVue, { unstyled: true }]],
    },
  });
  return { wrapper, router };
}

export function makeVocabulary(overrides: Partial<Vocabulary> = {}): Vocabulary {
  return {
    href: '/vocabularies/Health',
    contentHref: 'https://authority.example/vocabulary-manager/content/Health',
    name: 'Health',
    version: 2,
    description: 'Vocabulary defining health resource types.',
    status: 'ACTIVE',
    createdBy: 'ga-admin@example.com',
    creationDate: '2026-11-18T09:27:00Z',
    lastUpdateDate: '2026-11-18T09:27:00Z',
    ...overrides,
  };
}

export function makeVersion(overrides: Partial<VocabularyVersion> = {}): VocabularyVersion {
  return {
    href: '/vocabularies/Health/versions/2',
    contentHref: 'https://authority.example/vocabulary-manager/content/Health/versions/2',
    latestVersionHref: '/vocabularies/Health/versions/2',
    name: 'Health',
    version: 2,
    description: 'Vocabulary defining health resource types.',
    changelog: 'Added new concepts.',
    status: 'ACTIVE',
    createdBy: 'ga-admin@example.com',
    creationDate: '2026-11-18T09:27:00Z',
    lastUpdateDate: '2026-11-18T09:27:00Z',
    ...overrides,
  };
}

export function makeCreated(
  overrides: Partial<VocabularyVersionCreated> = {},
): VocabularyVersionCreated {
  return {
    ...makeVersion({ version: 1, changelog: 'Initial version.' }),
    validationWarnings: [],
    ...overrides,
  };
}

export function makeExternal(overrides: Partial<ExternalVocabulary> = {}): ExternalVocabulary {
  return {
    href: '/external-vocabularies/DublinCore',
    name: 'DublinCore',
    namespaceUri: 'http://purl.org/dc/terms',
    aliasUris: ['https://purl.org/dc/terms'],
    description: 'Cached copy of DCMI Metadata Terms.',
    createdBy: 'ga-admin@example.com',
    creationDate: '2026-11-18T09:27:00Z',
    ...overrides,
  };
}

export function makeSearchItem(
  overrides: Partial<VocabularySearchItem> = {},
): VocabularySearchItem {
  return {
    href: '/vocabularies/Health',
    contentHref: 'https://authority.example/vocabulary-manager/content/Health',
    name: 'Health',
    version: 2,
    status: 'ACTIVE',
    latest: true,
    ...overrides,
  };
}

export function pageOf<T>(
  items: T[],
  overrides: Partial<CollectionPage<T>> = {},
): CollectionPage<T> {
  return {
    page: 1,
    pageSize: 20,
    total: items.length,
    totalPages: items.length === 0 ? 0 : 1,
    items,
    ...overrides,
  };
}

export function makeIssue(overrides: Partial<ProblemIssue> = {}): ProblemIssue {
  return {
    type: 'urn:problem-type:belgif:input-validation:invalidInput',
    detail: 'Encountered invalid Turtle syntax.',
    in: 'body',
    name: 'vocabularyFile',
    location: 'line 3, column 14',
    ...overrides,
  };
}

export function makeProblem(overrides: Partial<Problem> = {}): Problem {
  return {
    type: 'urn:problem-type:belgif:badRequest',
    title: 'Bad Request',
    status: 400,
    detail: 'The input message is incorrect',
    ...overrides,
  };
}

export function apiError(status: number, detail: string, issues: ProblemIssue[] = []): ApiError {
  return new ApiError(status, makeProblem({ status, detail, issues }));
}

/** Sets the files of a file input and fires the change event. */
export async function chooseFile(wrapper: VueWrapper, selector: string, file: File): Promise<void> {
  const input = wrapper.find(selector);
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true });
  await input.trigger('change');
  // jsdom reads the file through FileReader, which needs a few macrotasks; a real
  // browser resolves File.text() in a microtask.
  await new Promise((resolve) => setTimeout(resolve, 20));
}

export function findButton(wrapper: VueWrapper, label: string) {
  const button = wrapper.findAll('button').find((candidate) => candidate.text() === label);
  if (!button) throw new Error(`Button with text '${label}' not found`);
  return button;
}

export const VALID_TURTLE = '@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .\n';

// n3 reports the error of this content on line 3.
export const INVALID_TURTLE =
  '@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .\nex:d ex:e .\n';
