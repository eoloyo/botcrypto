import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const getAccessTokenMock = vi.fn<() => Promise<string | null>>();
const loginMock = vi.fn();

vi.mock('../src/auth', () => ({
  getAccessToken: () => getAccessTokenMock(),
  login: () => loginMock(),
}));

vi.mock('../src/config', () => ({
  appConfig: { apiBase: '/v1' },
}));

import {
  ApiError,
  createExternalVocabulary,
  createVersion,
  createVocabulary,
  deleteExternalVocabulary,
  downloadExternalVocabularyContent,
  downloadVocabularyContent,
  getExternalVocabulary,
  getVersion,
  getVocabulary,
  listExternalVocabularies,
  listVocabularies,
  listVersions,
  patchVocabularyStatus,
  saveBlob,
  setUnauthorizedHandler,
} from '../src/api';

function response(init: {
  ok?: boolean;
  status?: number;
  statusText?: string;
  json?: () => Promise<unknown>;
  blob?: () => Promise<Blob>;
}): Response {
  return {
    ok: init.ok ?? true,
    status: init.status ?? 200,
    statusText: init.statusText ?? '',
    json: init.json ?? (async () => ({})),
    blob: init.blob ?? (async () => new Blob(['x'])),
  } as unknown as Response;
}

describe('api client', () => {
  beforeEach(() => {
    getAccessTokenMock.mockReset();
    getAccessTokenMock.mockResolvedValue('token-1');
    loginMock.mockReset();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    setUnauthorizedHandler(() => loginMock());
  });

  it('lists vocabularies with query parameters and bearer token', async () => {
    const fetchMock = vi.fn(async () => response({ json: async () => ({ items: [] }) }));
    vi.stubGlobal('fetch', fetchMock);
    await listVocabularies({
      name: 'Alpha',
      status: '',
      creationDate: undefined,
      page: 2,
      pageSize: 20,
    });
    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe('/v1/vocabularies?name=Alpha&page=2&pageSize=20');
    expect(new Headers(init.headers).get('Authorization')).toBe('Bearer token-1');
  });

  it('omits the Authorization header without a token', async () => {
    getAccessTokenMock.mockResolvedValue(null);
    const fetchMock = vi.fn(async () => response({ json: async () => ({ name: 'Alpha' }) }));
    vi.stubGlobal('fetch', fetchMock);
    await getVocabulary('Alpha Beta');
    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe('/v1/vocabularies/Alpha%20Beta');
    expect(new Headers(init.headers).has('Authorization')).toBe(false);
  });

  it('sends PATCH for status change and POST forms for create operations', async () => {
    const fetchMock = vi.fn(async () => response({ json: async () => ({}) }));
    vi.stubGlobal('fetch', fetchMock);
    await patchVocabularyStatus('Alpha', 'DEPRECATED');
    let call = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(call[0]).toBe('/v1/vocabularies/Alpha');
    expect(call[1].method).toBe('PATCH');
    expect(new Headers(call[1].headers).get('Content-Type')).toBe('application/json');
    expect(call[1].body).toBe(JSON.stringify({ status: 'DEPRECATED' }));

    await createVocabulary(new FormData());
    call = fetchMock.mock.calls[1] as unknown as [string, RequestInit];
    expect(call[0]).toBe('/v1/vocabularies');
    expect(call[1].method).toBe('POST');

    await createVersion('Alpha', new FormData());
    call = fetchMock.mock.calls[2] as unknown as [string, RequestInit];
    expect(call[0]).toBe('/v1/vocabularies/Alpha/versions');
    expect(call[1].method).toBe('POST');
  });

  it('builds version and external paths with encoding and paging', async () => {
    const fetchMock = vi.fn(async () => response({ json: async () => ({}) }));
    vi.stubGlobal('fetch', fetchMock);
    await listVersions('Alpha', { page: 3, pageSize: 100 });
    await getVersion('Alpha', 4);
    await listExternalVocabularies({ page: 1, pageSize: 20 });
    await getExternalVocabulary('Ext One');
    await deleteExternalVocabulary('Ext One');
    await createExternalVocabulary(new FormData());
    const urls = fetchMock.mock.calls.map((c) => (c as unknown as [string])[0]);
    expect(urls).toEqual([
      '/v1/vocabularies/Alpha/versions?page=3&pageSize=100',
      '/v1/vocabularies/Alpha/versions/4',
      '/v1/external-vocabularies?page=1&pageSize=20',
      '/v1/external-vocabularies/Ext%20One',
      '/v1/external-vocabularies/Ext%20One',
      '/v1/external-vocabularies',
    ]);
    const deleteInit = fetchMock.mock.calls[4] as unknown as [string, RequestInit];
    expect(deleteInit[1].method).toBe('DELETE');
  });

  it('returns undefined on 204', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => response({ status: 204, ok: true })),
    );
    const result = await deleteExternalVocabulary('Ext');
    expect(result).toBeUndefined();
  });

  it('downloads Turtle content with Accept header', async () => {
    const blob = new Blob(['@prefix ex: <http://example.org/> .']);
    const fetchMock = vi.fn(async () => response({ blob: async () => blob }));
    vi.stubGlobal('fetch', fetchMock);
    expect(await downloadVocabularyContent('Alpha')).toBe(blob);
    expect(await downloadVocabularyContent('Alpha', 2)).toBe(blob);
    expect(await downloadExternalVocabularyContent('Ext')).toBe(blob);
    const urls = fetchMock.mock.calls.map((c) => (c as unknown as [string])[0]);
    expect(urls).toEqual([
      '/v1/content/Alpha',
      '/v1/content/Alpha/versions/2',
      '/v1/external-vocabularies/Ext/content',
    ]);
    const [, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(new Headers(init.headers).get('Accept')).toBe('text/turtle');
  });

  it('throws ApiError with the problem body and calls the 401 handler', async () => {
    const problem = {
      type: 'urn:problem-type:simpl:unauthorized',
      title: 'Unauthorized',
      status: 401,
      detail: 'No token',
    };
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => response({ ok: false, status: 401, json: async () => problem })),
    );
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    await expect(listVocabularies({})).rejects.toMatchObject({
      status: 401,
      problem,
      message: 'No token',
    });
    expect(handler).toHaveBeenCalledOnce();
  });

  it('falls back to a generic problem when the error body is not JSON', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () =>
        response({
          ok: false,
          status: 502,
          statusText: 'Bad Gateway',
          json: async () => {
            throw new Error('not json');
          },
        }),
      ),
    );
    const error = await listVocabularies({}).catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    const apiError = error as ApiError;
    expect(apiError.status).toBe(502);
    expect(apiError.problem.type).toBe('urn:problem-type:belgif:internalServerError');
    expect(apiError.problem.detail).toBe('HTTP 502');
  });

  it('saves a blob through an anchor download', () => {
    const createObjectURL = vi.fn(() => 'blob:url');
    const revokeObjectURL = vi.fn();
    vi.stubGlobal('URL', { ...URL, createObjectURL, revokeObjectURL });
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    saveBlob(new Blob(['x']), 'file.ttl');
    expect(createObjectURL).toHaveBeenCalledOnce();
    expect(click).toHaveBeenCalledOnce();
    click.mockRestore();
  });
});
