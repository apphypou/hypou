import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
const completed = vi.hoisted(() => vi.fn().mockResolvedValue(2));
vi.mock('@/services/profileService', () => ({ getProfileCompletedTrades: completed }));
vi.mock('@/hooks/useRatings', () => ({ useUserRating: () => ({ data: null }) }));
vi.mock('@/integrations/supabase/client', () => ({ supabase: { from: () => ({ select: () => ({ eq: () => ({ or: async () => ({ count: 1 }) }) }) }) } }));
import { CardDetailContent } from '@/components/SwipeCard/CardDetailContent';
it('shows the same completed-trade count as the public profile, rather than private ongoing proposals', async () => {
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><MemoryRouter><CardDetailContent item={{ id: 'item', name: 'Item', market_value: 20000, profiles: { user_id: 'owner', display_name: 'Pessoa' } }} /></MemoryRouter></QueryClientProvider>);
  expect(await screen.findByText('2 trocas')).toBeInTheDocument();
  expect(screen.queryByText('1 troca')).not.toBeInTheDocument();
  expect(completed).toHaveBeenCalledWith('owner');
});
