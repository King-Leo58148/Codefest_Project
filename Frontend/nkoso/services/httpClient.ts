export type TokenKey = 'token' | 'refreshToken' | 'tokenExpiresIn';

export interface TokenStore {
  get(key: TokenKey): Promise<string | null>;
  set(key: TokenKey, value: string): Promise<void>;
  remove(key: TokenKey): Promise<void>;
}

export type RequestOptions = RequestInit & { auth?: boolean };

interface ClientConfig {
  fetch: typeof fetch;
  store: TokenStore;
  baseUrl: string;
  /** Called once the refresh token is refused: the user must log in again. */
  onSessionExpired: () => Promise<void> | void;
}

class HttpError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
  }
}

async function readError(response: Response): Promise<HttpError> {
  const text = await response.text();
  let parsed: { message?: string; error?: string } | undefined;
  try {
    parsed = JSON.parse(text);
  } catch {
    // not JSON
  }
  const message = parsed?.message || parsed?.error || text || response.statusText;
  return new HttpError(message || `HTTP ${response.status}`, response.status);
}

/**
 * Builds the app's request function. An expired access token is renewed with the
 * refresh token, once for however many requests failed together, and each is replayed.
 */
export function createRequest({ fetch: fetchFn, store, baseUrl, onSessionExpired }: ClientConfig) {
  let refreshing: Promise<boolean> | null = null;

  async function refresh(): Promise<boolean> {
    const refreshToken = await store.get('refreshToken');
    if (!refreshToken) {
      return false;
    }
    const response = await fetchFn(`${baseUrl}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    });
    if (!response.ok) {
      return false;
    }
    const session = (await response.json()) as { accessToken?: string; token?: string; refreshToken?: string; expiresIn?: number };
    const token = session.accessToken || session.token;
    if (!token) {
      return false;
    }
    await store.set('token', token);
    if (session.refreshToken) await store.set('refreshToken', session.refreshToken);
    if (session.expiresIn != null) await store.set('tokenExpiresIn', String(session.expiresIn));
    return true;
  }

  function refreshOnce(): Promise<boolean> {
    if (!refreshing) {
      refreshing = refresh()
        .catch(() => false)
        .finally(() => {
          refreshing = null;
        });
    }
    return refreshing;
  }

  async function send(path: string, options: RequestOptions): Promise<Response> {
    const { auth = true, ...init } = options;
    const token = auth ? await store.get('token') : null;
    const headers: Record<string, string> = {
      ...(init.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
      ...((init.headers as Record<string, string>) || {}),
    };
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }
    return fetchFn(`${baseUrl}${path}`, { ...init, headers });
  }

  // eslint-disable-next-line @typescript-eslint/no-explicit-any -- callers normalise the JSON themselves
  return async function request(path: string, options: RequestOptions = {}): Promise<any> {
    let response = await send(path, options);

    if (response.status === 401 && options.auth !== false) {
      if (await refreshOnce()) {
        response = await send(path, options);
      } else {
        await Promise.all([store.remove('token'), store.remove('refreshToken'), store.remove('tokenExpiresIn')]);
        await onSessionExpired();
        throw new HttpError('Your session has expired. Please log in again.', 401);
      }
    }

    if (!response.ok) {
      throw await readError(response);
    }

    const text = await response.text();
    if (!text) {
      return null;
    }
    try {
      return JSON.parse(text);
    } catch {
      return text;
    }
  };
}
