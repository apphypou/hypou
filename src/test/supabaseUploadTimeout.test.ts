import { createClient } from '@supabase/supabase-js';
import { afterEach, expect, it, vi } from 'vitest';
import { fetchWithUploadTimeout } from '@/lib/supabaseFetch';

afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); });
it('aborts a real SDK storage upload that never receives a response', async () => {
  vi.useFakeTimers();
  let signal: AbortSignal | undefined;
  vi.stubGlobal('fetch', vi.fn((_input, init) => new Promise((_resolve, reject) => {
    signal = init.signal;
    signal?.addEventListener('abort', () => reject(signal?.reason), { once: true });
  })));
  const client = createClient('http://127.0.0.1:55531', 'qa-public-key', {
    global: { fetch: fetchWithUploadTimeout },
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
  await fetchWithUploadTimeout('http://127.0.0.1:55531/storage/v1/object/items/qa.jpg', { method: 'POST' });
  expect(fetcher.mock.calls[0][1].signal).toBeInstanceOf(AbortSignal);
  await fetchWithUploadTimeout('http://127.0.0.1:55531/rest/v1/items', { method: 'GET' });
  expect(fetcher.mock.calls[1][1].signal).toBeUndefined();
});
it('preserves caller cancellation for upload requests', async () => {
  const fetcher = vi.fn().mockResolvedValue(new Response('{}', { status: 200 }));
  vi.stubGlobal('fetch', fetcher);
  const controller = new AbortController();
  await fetchWithUploadTimeout('http://127.0.0.1:55531/storage/v1/object/items/qa.jpg', { method: 'POST', signal: controller.signal });
  controller.abort();
  expect(fetcher.mock.calls[0][1].signal.aborted).toBe(true);
});
