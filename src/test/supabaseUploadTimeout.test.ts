import { createClient, isAuthRetryableFetchError } from '@supabase/supabase-js';
import { afterEach, expect, it, vi } from 'vitest';
import { fetchWithSupabaseTimeout, guardAndroidLocalLogout, LOCAL_LOGOUT_SESSION_CHANGED } from '@/lib/supabaseFetch';

afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); vi.restoreAllMocks(); });

it.each(['success', 'network failure'])('keeps a newer SDK session after local logout finishes with %s', async (outcome) => {
  const base = 'http://127.0.0.1:55531';
  const session = (id: string) => ({
    access_token: `access-${id}`, refresh_token: `refresh-${id}`,
    expires_at: Math.floor(Date.now() / 1000) + 3600, expires_in: 3600,
    token_type: 'bearer', user: { id },
  });
  const stored = new Map<string, string>([['qa-token', JSON.stringify(session('first'))]]);
  const storage = {
    getItem: (key: string) => stored.get(key) ?? null,
    setItem: (key: string, value: string) => { stored.set(key, value); },
    removeItem: (key: string) => { stored.delete(key); },
  };
  let receiveLogout!: (response: Response) => void;
  let loseLogout!: (error: Error) => void;
  let logoutStarted!: () => void;
  const waitingForLogout = new Promise<void>(resolve => { logoutStarted = resolve; });
  const fetcher = vi.fn((input: RequestInfo | URL) => {
    if (String(input).endsWith('/logout?scope=local')) {
      return new Promise<Response>((resolve, reject) => {
        receiveLogout = resolve;
        loseLogout = reject;
        logoutStarted();
      });
    }
    return Promise.resolve(Response.json(session('second')));
  });
  vi.stubGlobal('fetch', fetcher);
  const authFetch = guardAndroidLocalLogout(async () => storage.getItem('qa-token'));
  const client = createClient(base, 'qa-public-key', {
    global: { fetch: authFetch },
    auth: { storage, storageKey: 'qa-token', autoRefreshToken: false, detectSessionInUrl: false },
  });
  try {
    const logout = client.auth.signOut({ scope: 'local' });
    await waitingForLogout;
    const login = await client.auth.signInWithPassword({ email: 'next@hypou.local', password: 'test-only' });
    expect(login.data.user?.id).toBe('second');
    if (outcome === 'success') receiveLogout(new Response(null, { status: 204 }));
    else loseLogout(new Error('Network request failed'));
    expect((await logout).error?.code).toBe(LOCAL_LOGOUT_SESSION_CHANGED);
    expect((await client.auth.getSession()).data.session?.user.id).toBe('second');
  } finally {
    await client.auth.stopAutoRefresh();
  }
});

it('bounds a stalled SDK logout so the app can clear the local session', async () => {
  useFakeDeadline();
  const fetcher = vi.fn((_input, init) => new Promise((_resolve, reject) => {
    init.signal?.addEventListener('abort', () => reject(init.signal.reason), { once: true });
  }));
  vi.stubGlobal('fetch', fetcher);
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });
  const logout = client.auth.admin.signOut('qa-session-token');
  await vi.advanceTimersByTimeAsync(4999);
  const [url, init] = fetcher.mock.calls[0];
  expect(url).toContain('/auth/v1/logout');
  expect(init.signal).toBeInstanceOf(AbortSignal);
  expect(init.signal.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(init.signal.aborted).toBe(true);
  expect(isAuthRetryableFetchError((await logout).error)).toBe(true);
});

it('lets the SDK retry a renewal whose first response stalls', async () => {
  useFakeDeadline();
  const fetcher = vi.fn((_input, _init) => Promise.resolve(Response.json({
    access_token: 'renewed-access',
    refresh_token: 'renewed-refresh',
    expires_in: 3600,
    token_type: 'bearer',
    user: { id: 'qa-user' },
  }))).mockImplementationOnce((_input, init) => new Promise((_resolve, reject) => {
    init.signal?.addEventListener('abort', () => reject(init.signal.reason), { once: true });
  }));
  vi.stubGlobal('fetch', fetcher);
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });

  const refresh = client.auth.refreshSession({ refresh_token: 'original-refresh' });
  await vi.advanceTimersByTimeAsync(4999);
  expect(fetcher).toHaveBeenCalledTimes(1);
  const [url, init] = fetcher.mock.calls[0];
  expect(url).toContain('/auth/v1/token?grant_type=refresh_token');
  expect(init.signal).toBeInstanceOf(AbortSignal);
  expect(init.signal.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(201);
  expect(init.signal.aborted).toBe(true);
  expect(fetcher).toHaveBeenCalledTimes(2);
  expect(fetcher.mock.calls[1][1].signal.aborted).toBe(false);
  await expect(refresh).resolves.toMatchObject({
    error: null,
    data: { session: { refresh_token: 'renewed-refresh', user: { id: 'qa-user' } } },
  });
});

it('returns control after a stalled password sign-in without resending credentials', async () => {
  useFakeDeadline();
  const fetcher = vi.fn((_input, init) => new Promise((_resolve, reject) => {
    init.signal?.addEventListener('abort', () => reject(init.signal.reason), { once: true });
  }));
  vi.stubGlobal('fetch', fetcher);
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });

  const login = client.auth.signInWithPassword({ email: 'qa@example.test', password: 'qa-password' });
  await vi.advanceTimersByTimeAsync(4999);
  const [url, init] = fetcher.mock.calls[0];
  expect(url).toContain('/auth/v1/token?grant_type=password');
  expect(init.signal).toBeInstanceOf(AbortSignal);
  expect(init.signal.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(isAuthRetryableFetchError((await login).error)).toBe(true);
  expect(fetcher).toHaveBeenCalledOnce();
});

it('ends a stalled PKCE exchange without replaying its authorization code', async () => {
  useFakeDeadline();
  const fetcher = vi.fn((_input, init) => new Promise((_resolve, reject) => {
    init.signal?.addEventListener('abort', () => reject(init.signal.reason), { once: true });
  }));
  vi.stubGlobal('fetch', fetcher);
  const storage = {
    getItem: vi.fn((key: string) => key.endsWith('-code-verifier') ? JSON.stringify('qa-verifier') : null),
    setItem: vi.fn(),
    removeItem: vi.fn(),
  };
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { storage, storageKey: 'sb-qa-auth', autoRefreshToken: false, detectSessionInUrl: false, flowType: 'pkce' },
  });

  const exchange = client.auth.exchangeCodeForSession('qa-code');
  await vi.advanceTimersByTimeAsync(4999);
  const [url, init] = fetcher.mock.calls[0];
  expect(url).toContain('/auth/v1/token?grant_type=pkce');
  expect(init.signal).toBeInstanceOf(AbortSignal);
  expect(init.signal.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(isAuthRetryableFetchError((await exchange).error)).toBe(true);
  expect(fetcher).toHaveBeenCalledOnce();
  expect(storage.removeItem).toHaveBeenCalledWith('sb-qa-auth-code-verifier');
});

function useFakeDeadline() {
  vi.useFakeTimers();
  vi.spyOn(AbortSignal, 'timeout').mockImplementation((ms) => {
    const controller = new AbortController();
    setTimeout(() => controller.abort(new DOMException('Timed out', 'TimeoutError')), ms);
    return controller.signal;
  });
}

it('ends a stalled password update without repeating the mutation', async () => {
  useFakeDeadline();
  const fetcher = vi.fn((_input, init) => new Promise<Response>((_resolve, reject) => {
    init.signal?.addEventListener('abort', () => reject(init.signal.reason), { once: true });
  })).mockResolvedValueOnce(Response.json({
    access_token: 'qa-access', refresh_token: 'qa-refresh', expires_in: 3600,
    token_type: 'bearer', user: { id: 'qa-user' },
  }));
  vi.stubGlobal('fetch', fetcher);
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });
  expect((await client.auth.signInWithPassword({ email: 'qa@example.test', password: 'previous-qa' })).error).toBeNull();

  const update = client.auth.updateUser({ password: 'replacement-qa' });
  await vi.advanceTimersByTimeAsync(4999);
  expect(fetcher).toHaveBeenCalledTimes(2);
  const [url, init] = fetcher.mock.calls[1];
  expect(url).toContain('/auth/v1/user');
  expect(init.method).toBe('PUT');
  expect(init.signal).toBeInstanceOf(AbortSignal);
  expect(init.signal.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(isAuthRetryableFetchError((await update).error)).toBe(true);
  expect(fetcher).toHaveBeenCalledTimes(2);
});

it.each([
  ['/signup', (auth: ReturnType<typeof createClient>["auth"]) => auth.signUp({ email: 'qa@example.test', password: 'qa-password' })],
  ['/verify', (auth: ReturnType<typeof createClient>["auth"]) => auth.verifyOtp({ email: 'qa@example.test', token: '123456', type: 'signup' })],
  ['/resend', (auth: ReturnType<typeof createClient>["auth"]) => auth.resend({ email: 'qa@example.test', type: 'signup' })],
  ['/recover', (auth: ReturnType<typeof createClient>["auth"]) => auth.resetPasswordForEmail('qa@example.test')],
] as const)('releases a stalled auth request to %s without replaying it', async (path, action) => {
  useFakeDeadline();
  const fetcher = vi.fn((_input, init) => new Promise((_resolve, reject) => {
    init.signal?.addEventListener('abort', () => reject(init.signal.reason), { once: true });
  }));
  vi.stubGlobal('fetch', fetcher);
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });

  const result = action(client.auth);
  await vi.advanceTimersByTimeAsync(4999);
  const [url, init] = fetcher.mock.calls[0];
  expect(url).toContain('/auth/v1' + path);
  expect(init.signal).toBeInstanceOf(AbortSignal);
  expect(init.signal.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(isAuthRetryableFetchError((await result).error)).toBe(true);
  expect(fetcher).toHaveBeenCalledOnce();
});

it.each(['google', 'apple'] as const)('cancels the %s ID token exchange before a late response can save a session', async (provider) => {
  useFakeDeadline();
  let sendResponse!: (response: Response) => void;
  const fetcher = vi.fn((_input, init) => new Promise<Response>((resolve, reject) => {
    sendResponse = resolve;
    init.signal?.addEventListener('abort', () => reject(init.signal.reason), { once: true });
  }));
  vi.stubGlobal('fetch', fetcher);
  const storage = { getItem: vi.fn(() => null), setItem: vi.fn(), removeItem: vi.fn() };
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { storage, autoRefreshToken: false, detectSessionInUrl: false },
  });
  const onAuth = vi.fn();
  const { data: { subscription } } = client.auth.onAuthStateChange(onAuth);
  const login = client.auth.signInWithIdToken({ provider, token: 'qa-id-token' });

  await vi.advanceTimersByTimeAsync(19999);
  const [url, init] = fetcher.mock.calls[0];
  expect(url).toContain('/auth/v1/token?grant_type=id_token');
  expect(init.signal).toBeInstanceOf(AbortSignal);
  expect(init.signal.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(isAuthRetryableFetchError((await login).error)).toBe(true);

  sendResponse(Response.json({
    access_token: 'late-access', refresh_token: 'late-refresh', expires_in: 3600,
    token_type: 'bearer', user: { id: 'late-user' },
  }));
  await vi.advanceTimersByTimeAsync(1);
  expect(fetcher).toHaveBeenCalledOnce();
  expect(storage.setItem).not.toHaveBeenCalled();
  expect(onAuth).not.toHaveBeenCalledWith('SIGNED_IN', expect.anything());
  subscription.unsubscribe();
});

it('aborts a real SDK storage upload that never receives a response', async () => {
  useFakeDeadline();
  let signal: AbortSignal | undefined;
  vi.stubGlobal('fetch', vi.fn((_input, init) => new Promise((_resolve, reject) => {
    signal = init.signal;
    signal?.addEventListener('abort', () => reject(signal?.reason), { once: true });
  })));
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });
  const result = client.storage.from('chat-media-private').upload('qa/photo.jpg', new Blob(['qa'], { type: 'image/jpeg' }));
  await vi.advanceTimersByTimeAsync(119999);
  expect(signal).toBeDefined();
  expect(signal?.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(signal?.aborted).toBe(true);
  expect((await result).error).toBeTruthy();
});
it('preserves successful uploads and does not add a deadline to ordinary reads', async () => {
  const fetcher = vi.fn().mockResolvedValue(new Response('{}', { status: 200 }));
  vi.stubGlobal('fetch', fetcher);
  await fetchWithSupabaseTimeout('http://127.0.0.1:55531/storage/v1/object/items/qa.jpg', { method: 'POST' });
  expect(fetcher.mock.calls[0][1].signal).toBeInstanceOf(AbortSignal);
  await fetchWithSupabaseTimeout('http://127.0.0.1:55531/rest/v1/items', { method: 'GET' });
  expect(fetcher.mock.calls[1][1].signal).toBeUndefined();
});
it('preserves caller cancellation for upload requests', async () => {
  const fetcher = vi.fn().mockResolvedValue(new Response('{}', { status: 200 }));
  vi.stubGlobal('fetch', fetcher);
  const controller = new AbortController();
  await fetchWithSupabaseTimeout('http://127.0.0.1:55531/storage/v1/object/items/qa.jpg', { method: 'POST', signal: controller.signal });
  controller.abort();
  expect(fetcher.mock.calls[0][1].signal.aborted).toBe(true);
});

it('aborts a stalled signed preview without using the upload deadline', async () => {
  useFakeDeadline();
  let signal: AbortSignal | undefined;
  vi.stubGlobal('fetch', vi.fn((_input, init) => new Promise((_resolve, reject) => {
    signal = init.signal;
    signal?.addEventListener('abort', () => reject(signal?.reason), { once: true });
  })));
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithSupabaseTimeout },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });
  const result = client.storage.from('item-images').createSignedUrls(['qa/photo.jpg'], 600);
  await vi.advanceTimersByTimeAsync(7999);
  expect(signal?.aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(signal?.aborted).toBe(true);
  expect((await result).error).toBeTruthy();
});

it.each([
  ['sign/chat-media-private/qa/photo.jpg', 8000],
  ['chat-media-private/qa/photo.jpg', 120000],
])('keeps the deadline for %s after response headers arrive', async (path, deadline) => {
  useFakeDeadline();
  vi.stubGlobal('fetch', vi.fn(async (_input, init) => new Response(new ReadableStream({
    start(controller) {
      controller.enqueue(new TextEncoder().encode('{'));
      init.signal.addEventListener('abort', () => controller.error(init.signal.reason), { once: true });
    },
  }))));
  const response = await fetchWithSupabaseTimeout(`http://127.0.0.1:55531/storage/v1/object/${path}`, { method: 'POST' });
  const body = expect(response.json()).rejects.toMatchObject({ name: 'TimeoutError' });
  await vi.advanceTimersByTimeAsync(deadline);
  await body;
});
