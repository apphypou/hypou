import { beforeEach, describe, expect, it, vi } from 'vitest';
import { renderHook, waitFor, act } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
const state = vi.hoisted(() => ({ failing: false, native: vi.fn(), share: vi.fn() }));
vi.mock('@capacitor/core', () => ({ Capacitor: { isNativePlatform: state.native } }));
vi.mock('@capacitor/share', () => ({ Share: { share: state.share } }));
vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'qa-user' } }) }));
vi.mock('@/hooks/useRealtimeInvalidate', () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock('@/services/itemMediaService', () => ({ resolveItemsMedia: async (x: unknown) => x }));
vi.mock('@/integrations/supabase/client', () => ({ supabase: {
  from: (table: string) => {
    let head = false, completed = false;
    const chain = {
      select: (_: string, opts?: { head?: boolean }) => { head = !!opts?.head; return chain; },
      eq: (key: string) => { if (key === 'status') completed = true; return chain; },
      neq: () => chain, order: () => chain, or: () => chain,
      single: async () => ({ data: { user_id: 'qa-user' }, error: null }),
      then: (resolve: (x: unknown) => unknown) => Promise.resolve({
        data: table === 'ratings' ? [{ score: 5 }] : [],
        count: head ? (state.failing ? null : completed ? 2 : 7) : null,
        error: state.failing && head ? { message: 'backend unavailable' } : null,
      }).then(resolve),
    };
    return chain;
  },
} }));
import { useProfile } from '@/hooks/useProfile';
import { shareContent } from '@/lib/share';
const content = { title: 'QA', text: 'QA', url: 'http://127.0.0.1:55531/usuario/qa' };
beforeEach(() => { state.failing = false; vi.clearAllMocks(); state.native.mockReturnValue(true); });
describe('QA regressions', () => {
  it('normalizes native cancellation to AbortError and preserves real failures', async () => {
    for (const error of [new Error('Share canceled'), { message: 'Share canceled' }]) {
      state.share.mockRejectedValueOnce(error);
      await expect(shareContent(content)).rejects.toMatchObject({ name: 'AbortError' });
    }
    const failure = new Error('Error sharing item'); state.share.mockRejectedValueOnce(failure);
    await expect(shareContent(content)).rejects.toBe(failure);
  });
  it('retains successful statistics when a refetch fails and recovers', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const { result, unmount } = renderHook(() => useProfile(), { wrapper: ({ children }) => <QueryClientProvider client={client}>{children}</QueryClientProvider> });
    await waitFor(() => expect(result.current.stats?.totalTrades).toBe(2));
    state.failing = true;
    await act(async () => { await client.invalidateQueries({ queryKey: ['profile-stats', 'qa-user'] }); });
    expect(client.getQueryState(['profile-stats', 'qa-user'])?.status).toBe('error');
    expect(result.current.stats).toMatchObject({ totalTrades: 2, totalProposals: 7, rating: 5 });
    state.failing = false;
    await act(async () => { await client.invalidateQueries({ queryKey: ['profile-stats', 'qa-user'] }); });
    expect(client.getQueryState(['profile-stats', 'qa-user'])?.status).toBe('success');
    unmount(); client.clear();
  });
  it('does not manufacture zeros when the first statistics load fails', async () => {
    state.failing = true;
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const { result, unmount } = renderHook(() => useProfile(), { wrapper: ({ children }) => <QueryClientProvider client={client}>{children}</QueryClientProvider> });
    await waitFor(() => expect(client.getQueryState(['profile-stats', 'qa-user'])?.fetchStatus).toBe('idle'));
    expect(result.current.stats).toBeUndefined();
    unmount(); client.clear();
  });
});
