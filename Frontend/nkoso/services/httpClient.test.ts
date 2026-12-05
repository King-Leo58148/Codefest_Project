import assert from 'node:assert/strict';
import test from 'node:test';

import { createRequest, type TokenStore } from './httpClient';

type Call = { url: string; init: RequestInit };

function memoryStore(initial: Record<string, string>): TokenStore & { data: Record<string, string> } {
  const data = { ...initial };
  return {
    data,
    async get(key) { return data[key] ?? null; },
    async set(key, value) { data[key] = value; },
    async remove(key) { delete data[key]; },
  };
}

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

function setup(refreshOk: boolean) {
  const calls: Call[] = [];
  const store = memoryStore({ token: 'old', refreshToken: 'r1' });
  let expired = 0;
  const fetchFn = async (url: string, init: RequestInit = {}) => {
    calls.push({ url, init });
    if (url.endsWith('/auth/refresh')) {
      await new Promise((resolve) => setTimeout(resolve, 5));
      return refreshOk
        ? json(200, { accessToken: 'new', refreshToken: 'r2', expiresIn: 3600 })
        : json(401, { error: 'Refresh token not found' });
    }
    const auth = (init.headers as Record<string, string>).Authorization;
    return auth === 'Bearer new' ? json(200, { ok: url }) : json(401, { error: 'expired' });
  };
  const request = createRequest({
    fetch: fetchFn as typeof fetch,
    store,
    baseUrl: 'https://api.test',
    onSessionExpired: async () => { expired++; },
  });
  return { calls, store, request, expired: () => expired };
}

test('a 401 refreshes once with the refresh token and replays the request', async () => {
  const { calls, store, request } = setup(true);
  assert.deepEqual(await request('/api/deals/mine'), { ok: 'https://api.test/api/deals/mine' });
  const refreshes = calls.filter((c) => c.url.endsWith('/auth/refresh'));
  assert.equal(refreshes.length, 1);
  assert.deepEqual(JSON.parse(String(refreshes[0].init.body)), { refreshToken: 'r1' });
  assert.equal(store.data.token, 'new');
  assert.equal(store.data.refreshToken, 'r2');
  assert.equal(calls.length, 3);
});

test('a failed refresh ends the session', async () => {
  const { store, request, expired } = setup(false);
  await assert.rejects(request('/api/deals/mine'), /log in again/i);
  assert.equal(store.data.token, undefined);
  assert.equal(store.data.refreshToken, undefined);
  assert.equal(expired(), 1);
});

test('concurrent 401s share one refresh', async () => {
  const { calls, request } = setup(true);
  await Promise.all([request('/a'), request('/b'), request('/c')]);
  assert.equal(calls.filter((c) => c.url.endsWith('/auth/refresh')).length, 1);
});

test('a refused login is not treated as an expired session', async () => {
  const { calls, request, expired } = setup(true);
  await assert.rejects(request('/auth/login', { method: 'POST', auth: false }), /expired/);
  assert.equal(calls.length, 1);
  assert.equal(expired(), 0);
});
