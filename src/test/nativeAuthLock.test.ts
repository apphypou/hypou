import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const platform = vi.hoisted(() => ({ native: true, name: 'android' }));
vi.mock('@capacitor/core', () => ({
  Capacitor: { isNativePlatform: () => platform.native, getPlatform: () => platform.name },
  registerPlugin: () => ({
    read: async () => ({ present: false }),
    write: async () => undefined,
  }),
}));
const clients: Array<{ auth: { stopAutoRefresh: () => Promise<void> } }> = [];
let request: ReturnType<typeof vi.fn>;

beforeEach(() => {
  vi.resetModules();
  vi.useFakeTimers();
  localStorage.clear();
  vi.stubEnv('VITE_APP_ENV', 'staging');
  vi.stubEnv('VITE_SUPABASE_URL', 'http://127.0.0.1:55531');
  vi.stubEnv('VITE_SUPABASE_PUBLISHABLE_KEY', 'qa-anonymous-key');
  request = vi.fn((_name, options) => new Promise((_resolve, reject) => {
    options.signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')), { once: true });
  }));
  vi.stubGlobal('navigator', { locks: { request } });
});
afterEach(async () => {
  await Promise.all(clients.splice(0).map(c => c.auth.stopAutoRefresh()));
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

async function client() {
  const { supabase } = await import('@/integrations/supabase/client');
  clients.push(supabase);
  return supabase;
}

describe('native authentication locking', () => {
  it.each(['android', 'ios'])('native %s initializes and reads sessions when browser LockManager stalls', async name => {
    platform.native = true; platform.name = name;
    const c = await client();
    const reads = Promise.all([c.auth.getSession(), c.auth.getSession()]);
    const assertion = expect(reads).resolves.toEqual([
      { data: { session: null }, error: null }, { data: { session: null }, error: null },
    ]);
    await vi.advanceTimersByTimeAsync(10_001);
    await assertion;
    expect(request).not.toHaveBeenCalled();
  });

  it('native lock still serializes concurrent operations', async () => {
    platform.native = true;
    const c = await client();
    const lock = (c.auth as unknown as { lock: <T>(key: string, timeout: number, fn: () => Promise<T>) => Promise<T> }).lock;
    let release!: () => void;
    const order: string[] = [];
    const first = lock('qa-auth-concurrency', 10_000, async () => { order.push('first'); await new Promise<void>(r => { release = r; }); });
    const second = lock('qa-auth-concurrency', 10_000, async () => { order.push('second'); });
    await vi.advanceTimersByTimeAsync(1);
    expect(order).toEqual(['first']);
    release();
    await Promise.all([first, second]);
    expect(order).toEqual(['first', 'second']);
  });

  it('web retains browser coordination', async () => {
    platform.native = false; platform.name = 'web';
    request.mockImplementation((name, _options, fn) => Promise.resolve(fn({ name, mode: 'exclusive' })));
    const c = await client();
    await expect(c.auth.getSession()).resolves.toEqual({ data: { session: null }, error: null });
    expect(request).toHaveBeenCalled();
  });
});
