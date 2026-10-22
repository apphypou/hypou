import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { FunctionsFetchError, FunctionsHttpError } from '@supabase/supabase-js';
const state = vi.hoisted(() => ({ invoke: vi.fn() }));
vi.mock('@/integrations/supabase/client', () => ({ supabase: { functions: { invoke: state.invoke } } }));
vi.mock('@/lib/observability', () => ({ createTraceId: () => 'price-test', logError: vi.fn(), logInfo: vi.fn(), logWarn: vi.fn() }));
import { validateItemPrice } from '@/services/itemService';
const valid = { data: { valid: true, suggested_min_cents: 100, suggested_max_cents: 200 }, error: null };
beforeEach(() => { vi.useFakeTimers(); state.invoke.mockReset(); });
afterEach(() => vi.useRealTimers());
it('recovers once from the recorded transport failure using the same request', async () => {
  state.invoke.mockResolvedValueOnce({ data: null, error: new FunctionsFetchError(new TypeError('network')) }).mockResolvedValueOnce(valid);
  const result = validateItemPrice('Porsche', 'Carros & Motos', 'used', 150, undefined, true);
  await vi.runAllTimersAsync();
  expect(await result).toMatchObject({ valid: true, unavailable: false, suggestedMin: 100 });
  expect(state.invoke).toHaveBeenCalledTimes(2);
  expect(state.invoke.mock.calls[0]).toEqual(state.invoke.mock.calls[1]);
});
it('stops after two failed transport attempts and reports unavailability', async () => {
  state.invoke.mockResolvedValue({ data: null, error: new FunctionsFetchError(new TypeError('network')) });
  const result = validateItemPrice('Porsche', 'Carros & Motos', 'used', 150, undefined, true);
  await vi.runAllTimersAsync();
  expect(await result).toMatchObject({ unavailable: true });
  expect(state.invoke).toHaveBeenCalledTimes(2);
});
it('does not retry an HTTP authorization error or a cancelled request', async () => {
  for (const error of [new FunctionsHttpError(new Response('{}', { status: 403 })), new FunctionsFetchError(new DOMException('aborted', 'AbortError'))]) {
    state.invoke.mockReset().mockResolvedValue({ data: null, error });
    const result = validateItemPrice('Porsche', 'Carros & Motos', 'used', 150, undefined, true);
    await vi.runAllTimersAsync();
    expect(await result).toMatchObject({ unavailable: true });
    expect(state.invoke).toHaveBeenCalledTimes(1);
  }
});
