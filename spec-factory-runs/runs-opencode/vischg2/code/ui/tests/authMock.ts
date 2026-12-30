import { computed, reactive } from 'vue';

// The mocked '@/auth' module. Spec files register it with:
//   vi.mock('@/auth', async () => await import('./authMock'))
export const authState = reactive({
  status: 'authenticated' as string,
  userName: 'ga-admin' as string | null,
  roles: ['GA_VOCABULARY_ADMIN'] as string[],
  error: null as string | null,
});

export const isAdmin = computed(() => authState.roles.includes('GA_VOCABULARY_ADMIN'));
export const isViewer = computed(() => authState.roles.includes('GA_VOCABULARY_VIEWER'));
export const canRead = computed(() => isAdmin.value || isViewer.value);

export const ROLE_ADMIN = 'GA_VOCABULARY_ADMIN';
export const ROLE_VIEWER = 'GA_VOCABULARY_VIEWER';

export const login = vi.fn();
export const logout = vi.fn();
export const getToken = vi.fn(async () => 'test-token');
export const initAuth = vi.fn(async () => {});

export function resetAuth(roles: string[] = ['GA_VOCABULARY_ADMIN']): void {
  authState.status = 'authenticated';
  authState.userName = 'ga-admin';
  authState.roles = roles;
  authState.error = null;
  login.mockClear();
  logout.mockClear();
}
