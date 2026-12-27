import { flushPromises, mount } from "@vue/test-utils";
import PrimeVue from "primevue/config";
import { beforeEach, describe, expect, it, vi } from "vitest";
import ActionsMenu from "../src/components/ActionsMenu.vue";
import VocabularyList from "../src/views/VocabularyList.vue";
import VocabularyDetails from "../src/views/VocabularyDetails.vue";
import VocabularyCreate from "../src/views/VocabularyCreate.vue";
import VocabularyUpdate from "../src/views/VocabularyUpdate.vue";
import ExternalList from "../src/views/ExternalList.vue";
import ExternalForm from "../src/views/ExternalForm.vue";
import type { Vocabulary, VocabularyVersion } from "../src/types";

Object.defineProperty(window, "matchMedia", {
  writable: true,
  value: vi.fn().mockImplementation((query: string) => ({
    matches: false,
    media: query,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
  })),
});

const mocks = vi.hoisted(() => ({
  admin: true,
  route: { params: {} as Record<string, string> },
  push: vi.fn(),
  apiFetch: vi.fn(),
  apiContent: vi.fn(),
  downloadFile: vi.fn(),
}));

vi.mock("../src/auth", () => ({
  isAdmin: () => mocks.admin,
  hasVocabularyRole: () => true,
  roles: () => (mocks.admin ? ["GA_VOCABULARY_ADMIN"] : []),
  token: vi.fn().mockResolvedValue("token"),
  login: vi.fn(),
  logout: vi.fn(),
  authentication: Promise.resolve(true),
}));

vi.mock("../src/api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("../src/api")>();
  return {
    ...actual,
    apiFetch: mocks.apiFetch,
    apiContent: mocks.apiContent,
    downloadFile: mocks.downloadFile,
  };
});

vi.mock("vue-router", () => ({
  useRouter: () => ({ push: mocks.push }),
  useRoute: () => mocks.route,
}));

const vocabulary: Vocabulary = {
  href: "/vocabularies/Health",
  contentHref: "https://authority.example/vocabulary-manager/content/Health",
  name: "Health",
  version: 2,
  description: "Latest description",
  status: "DEPRECATED",
  createdBy: "ga-admin@example.com",
  creationDate: "2026-01-01T00:00:00Z",
  lastUpdateDate: "2026-01-02T00:00:00Z",
};

const versions: VocabularyVersion[] = [
  {
    href: "/vocabularies/Health/versions/2",
    contentHref:
      "https://authority.example/vocabulary-manager/content/Health/versions/2",
    latestVersionHref: "/vocabularies/Health/versions/2",
    name: "Health",
    version: 2,
    description: "Second",
    changelog: "Second version.",
    status: "ACTIVE",
    createdBy: "ga-admin@example.com",
    creationDate: "2026-01-02T00:00:00Z",
    lastUpdateDate: "2026-01-02T00:00:00Z",
  },
  {
    href: "/vocabularies/Health/versions/1",
    contentHref:
      "https://authority.example/vocabulary-manager/content/Health/versions/1",
    latestVersionHref: "/vocabularies/Health/versions/2",
    name: "Health",
    version: 1,
    description: "First",
    changelog: "Initial version.",
    status: "DEPRECATED",
    createdBy: "ga-admin@example.com",
    creationDate: "2026-01-01T00:00:00Z",
    lastUpdateDate: "2026-01-02T00:00:00Z",
  },
];

function mountView(view: unknown) {
  return mount(view as never, {
    global: {
      plugins: [[PrimeVue, { unstyled: true }]],
      stubs: {
        RouterLink: {
          props: ["to"],
          template: '<a :href="to"><slot /></a>',
        },
      },
    },
  });
}

beforeEach(() => {
  mocks.admin = true;
  mocks.route.params = {};
  mocks.push.mockReset();
  mocks.apiFetch.mockReset();
  mocks.apiContent.mockReset();
  mocks.downloadFile.mockReset();
});

describe("vocabulary views", () => {
  it("shows the decided list columns and deprecation warning", async () => {
    mocks.apiFetch.mockResolvedValue({
      page: 1,
      totalPages: 1,
      total: 1,
      pageSize: 20,
      items: [vocabulary],
    });
    const wrapper = mountView(VocabularyList);
    await flushPromises();
    expect(wrapper.text()).toContain("Latest version");
    expect(wrapper.text()).toContain("Health");
    expect(wrapper.find("[role='img']").attributes("aria-label")).toBe(
      "This vocabulary is deprecated. Its use is discouraged.",
    );
    expect(wrapper.findComponent(ActionsMenu).props("label")).toBe(
      "Actions for Health",
    );
    expect(wrapper.find("th").attributes("aria-sort")).toBe("ascending");
  });

  it("shows version details and the latest ACTIVE version link", async () => {
    mocks.route.params = { name: "Health", version: "1" };
    mocks.apiFetch.mockImplementation((path: string) => {
      if (path === "/v1/vocabularies/Health") {
        return Promise.resolve({ ...vocabulary, status: "ACTIVE" });
      }
      return Promise.resolve({
        page: 1,
        totalPages: 1,
        total: 2,
        pageSize: 100,
        items: versions,
      });
    });
    const wrapper = mountView(VocabularyDetails);
    await flushPromises();
    expect(wrapper.find("section[aria-label='Version 1']").exists()).toBe(true);
    expect(wrapper.text()).toContain("This version is deprecated.");
    expect(wrapper.text()).toContain("Latest ACTIVE version: 2");
  });

  it("checks every create field on submit without sending invalid data", async () => {
    const wrapper = mountView(VocabularyCreate);
    await wrapper.find("form").trigger("submit");
    await flushPromises();
    expect(wrapper.text()).toContain("Name must be 3 to 64 characters");
    expect(wrapper.text()).toContain("Description is required");
    expect(wrapper.text()).toContain("Vocabulary file is required.");
    expect(mocks.apiFetch).not.toHaveBeenCalled();
  });

  it("shows the authorized-only message on the create route", () => {
    mocks.admin = false;
    const wrapper = mountView(VocabularyCreate);
    expect(wrapper.text()).toContain(
      "You are not authorized to perform this action.",
    );
    expect(wrapper.find("form").exists()).toBe(false);
  });

  it("pre-fills the update form and shows the next version", async () => {
    mocks.route.params = { name: "Health" };
    mocks.apiFetch.mockResolvedValue(vocabulary);
    mocks.apiContent.mockResolvedValue(
      new Blob(["@prefix ex: <http://example.com/> ."]),
    );
    const wrapper = mountView(VocabularyUpdate);
    await flushPromises();
    expect(wrapper.text()).toContain(
      "Submitting creates version 3 and deprecates every older ACTIVE version.",
    );
    expect(wrapper.text()).toContain("Health.ttl (current content)");
    expect(
      (wrapper.find("#description").element as HTMLTextAreaElement).value,
    ).toBe("Latest description");
  });

  it("lists external vocabularies with registration and row actions", async () => {
    mocks.apiFetch.mockResolvedValue({
      page: 1,
      totalPages: 1,
      total: 1,
      pageSize: 20,
      items: [
        {
          href: "/external-vocabularies/DublinCore",
          name: "DublinCore",
          namespaceUri: "http://purl.org/dc/terms/",
          aliasUris: [],
          createdBy: "ga-admin@example.com",
          creationDate: "2026-01-01T00:00:00Z",
        },
      ],
    });
    const wrapper = mountView(ExternalList);
    await flushPromises();
    expect(wrapper.text()).toContain("DublinCore");
    expect(wrapper.text()).toContain("http://purl.org/dc/terms/");
    expect(wrapper.text()).toContain("Register external vocabulary +");
    expect(wrapper.findComponent(ActionsMenu).props("label")).toBe(
      "Actions for DublinCore",
    );
  });

  it("validates all external registration fields before sending", async () => {
    const wrapper = mountView(ExternalForm);
    await wrapper.find("form").trigger("submit");
    await flushPromises();
    expect(wrapper.text()).toContain("Namespace URI must be an absolute URI");
    expect(wrapper.text()).toContain("Vocabulary file is required.");
    expect(mocks.apiFetch).not.toHaveBeenCalled();
  });
});
