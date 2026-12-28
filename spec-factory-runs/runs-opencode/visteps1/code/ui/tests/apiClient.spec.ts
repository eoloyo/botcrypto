import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, apiDownload, apiRequest, configureApiClient } from '@/api/client';
import { makeIssue, makeProblem } from './helpers';

function jsonResponse(
  status: number,
  body: unknown,
  headers: Record<string, string> = {},
): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    headers: new Headers(headers),
    json: async () => body,
    text: async () => (typeof body === 'string' ? body : JSON.stringify(body)),
    blob: async () => new Blob([typeof body === 'string' ? body : JSON.stringify(body)]),
  } as Response;
}

describe('apiRequest', () => {
  const fetchMock = vi.fn();
  const onUnauthorized = vi.fn();

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
    onUnauthorized.mockReset();
    configureApiClient({
      tokenProvider: async () => 'test-token',
      onUnauthorized,
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('sends the Bearer token and builds the query string under /v1', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, { items: [] }));
    await apiRequest('/vocabularies', {
      query: { page: 1, pageSize: 20, name: '', status: undefined, sort: 'name' },
    });
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/v1/vocabularies?page=1&pageSize=20&sort=name');
    const headers = init.headers as Record<string, string>;
    expect(headers.Authorization).toBe('Bearer test-token');
    expect(headers.Accept).toBe('application/json');
  });

  it('sends a JSON body with the JSON content type', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, { status: 'ACTIVE' }));
    await apiRequest('/vocabularies/Health', {
      method: 'PATCH',
      json: { status: 'DEPRECATED' },
    });
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/v1/vocabularies/Health');
    expect(init.method).toBe('PATCH');
    const headers = init.headers as Record<string, string>;
    expect(headers['Content-Type']).toBe('application/json');
    expect(init.body).toBe(JSON.stringify({ status: 'DEPRECATED' }));
  });

  it('does not set the content type by hand for multipart bodies', async () => {
    fetchMock.mockResolvedValue(jsonResponse(201, { version: 1 }));
    const formData = new FormData();
    formData.append('name', 'Health');
    await apiRequest('/vocabularies', { method: 'POST', formData });
    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    const headers = init.headers as Record<string, string>;
    expect(headers['Content-Type']).toBeUndefined();
    expect(init.body).toBe(formData);
  });

  it('redirects to login on a 401 and throws an ApiError (D18)', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse(401, makeProblem({ status: 401, detail: 'Unauthorized' })),
    );
    await expect(apiRequest('/vocabularies')).rejects.toMatchObject({
      name: 'ApiError',
      status: 401,
    });
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it('parses a problem+json error with its issues', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse(
        400,
        makeProblem({
          status: 400,
          detail: 'The input message is incorrect',
          issues: [makeIssue()],
        }),
      ),
    );
    const error = await apiRequest('/vocabularies', { method: 'POST' }).catch(
      (caught: unknown) => caught,
    );
    expect(error).toBeInstanceOf(ApiError);
    const apiError = error as ApiError;
    expect(apiError.status).toBe(400);
    expect(apiError.detail).toBe('The input message is incorrect');
    expect(apiError.issues).toHaveLength(1);
    expect(apiError.issues[0].location).toBe('line 3, column 14');
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('returns undefined for a 204 and text for a text response', async () => {
    fetchMock.mockResolvedValue(jsonResponse(204, null));
    await expect(
      apiRequest('/external-vocabularies/DublinCore', { method: 'DELETE' }),
    ).resolves.toBeUndefined();

    fetchMock.mockResolvedValue(jsonResponse(200, '@prefix ex: <http://example.org/> .'));
    await expect(
      apiRequest('/content/Health', { accept: 'text/turtle', responseType: 'text' }),
    ).resolves.toBe('@prefix ex: <http://example.org/> .');
    const [, init] = fetchMock.mock.calls[1] as [string, RequestInit];
    expect((init.headers as Record<string, string>).Accept).toBe('text/turtle');
  });
});

describe('apiDownload', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
    configureApiClient({ tokenProvider: async () => 'test-token' });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('requests Turtle and reads the filename from Content-Disposition (D29)', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse(200, 'turtle-bytes', {
        'Content-Disposition': 'attachment; filename="Health-v2.ttl"',
      }),
    );
    const download = await apiDownload('/content/Health/versions/2');
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/v1/content/Health/versions/2');
    expect((init.headers as Record<string, string>).Accept).toBe('text/turtle');
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer test-token');
    expect(download.filename).toBe('Health-v2.ttl');
    expect(download.blob).toBeInstanceOf(Blob);
  });

  it('throws an ApiError for a failed download', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse(404, makeProblem({ status: 404, detail: 'Not found.' })),
    );
    await expect(apiDownload('/content/Missing')).rejects.toMatchObject({ status: 404 });
  });
});
