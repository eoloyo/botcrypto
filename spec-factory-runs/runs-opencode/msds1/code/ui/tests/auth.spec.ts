import { afterEach, describe, expect, it } from 'vitest';
import {
  authState,
  decodeJwtPayload,
  hasAnyRole,
  isAdmin,
  rolesFromAccessToken,
  toAppUser,
} from '../src/auth';
import type { User } from 'oidc-client-ts';

function makeToken(payload: Record<string, unknown>): string {
  const encoded = btoa(JSON.stringify(payload))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
  return `header.${encoded}.signature`;
}

describe('auth helpers', () => {
  afterEach(() => {
    authState.user = null;
  });

  it('decodes JWT payloads and handles malformed tokens', () => {
    expect(decodeJwtPayload(makeToken({ sub: 'abc' }))).toEqual({ sub: 'abc' });
    expect(decodeJwtPayload('not-a-jwt')).toEqual({});
    expect(decodeJwtPayload('a.%%%.c')).toEqual({});
  });

  it('extracts realm roles only when present as strings', () => {
    const token = makeToken({ realm_access: { roles: ['GA_VOCABULARY_ADMIN', 7, 'other'] } });
    expect(rolesFromAccessToken(token)).toEqual(['GA_VOCABULARY_ADMIN', 'other']);
    expect(rolesFromAccessToken(makeToken({}))).toEqual([]);
    expect(rolesFromAccessToken(makeToken({ realm_access: { roles: 'x' } }))).toEqual([]);
  });

  it('builds the app user from email, preferred_username or subject', () => {
    const user = {
      access_token: makeToken({
        sub: 's1',
        email: 'a@example.org',
        realm_access: { roles: ['GA_VOCABULARY_ADMIN'] },
      }),
    } as User;
    expect(toAppUser(user)).toEqual({
      accessToken: user.access_token,
      roles: ['GA_VOCABULARY_ADMIN'],
      subject: 's1',
      displayName: 'a@example.org',
    });

    const noEmail = {
      access_token: makeToken({ sub: 's2', preferred_username: 'pref' }),
    } as User;
    expect(toAppUser(noEmail).displayName).toBe('pref');

    const subjectOnly = { access_token: makeToken({ sub: 's3' }) } as User;
    expect(toAppUser(subjectOnly).displayName).toBe('s3');
  });

  it('checks roles from authState', () => {
    expect(isAdmin()).toBe(false);
    expect(hasAnyRole()).toBe(false);
    authState.user = {
      accessToken: 'x',
      roles: ['GA_VOCABULARY_ADMIN'],
      subject: 's',
      displayName: 'd',
    };
    expect(isAdmin()).toBe(true);
    expect(hasAnyRole()).toBe(true);
    authState.user.roles = ['GA_VOCABULARY_VIEWER'];
    expect(isAdmin()).toBe(false);
    expect(hasAnyRole()).toBe(true);
    authState.user.roles = [];
    expect(hasAnyRole()).toBe(false);
  });
});
