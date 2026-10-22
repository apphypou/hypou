import { render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { expect, it, vi } from 'vitest';

vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'viewer' } }) }));
vi.mock('react-router-dom', () => ({ useParams: () => ({ userId: 'owner' }), useNavigate: () => vi.fn() }));
vi.mock('@/hooks/useRatings', () => ({ useUserRating: () => ({ data: null }), useUserRatingsList: () => ({ data: [] }) }));
vi.mock('@/services/wishlistService', () => ({ getProfileWishlist: async () => [
  { id: 'wish-1', name: 'Porsche 911', category: 'Carros & Motos', brand_model: 'Carrera', details: 'Azul' },
  { id: 'wish-2', name: 'Notebook', category: 'Eletrônicos' },
] }));
vi.mock('@/integrations/supabase/client', () => ({ supabase: { from: (table: string) => {
  const query = {
    select: () => query,
    eq: () => query,
    gt: () => query,
    single: async () => ({ data: { display_name: 'Pessoa' } }),
    or: async () => ({ count: 0 }),
    order: async () => ({ data: table === 'items' ? [
      { id: 'item', name: 'Relógio', market_value: 20000, category: 'Moda', item_images: [] },
    ] : [] }),
  };
  return query;
} } }));
import PerfilUsuario from '@/pages/PerfilUsuario';

it('shows active listings before a compact wishlist, followed by reviews', async () => {
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><PerfilUsuario /></QueryClientProvider>);
  await screen.findByText('Porsche 911');
  const headings = screen.getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent?.trim());
  expect(headings).toEqual(['Anúncios Ativos', 'Itens desejados', 'Comentários']);
  expect(screen.getByText('Relógio')).toBeInTheDocument();
  const wishes = screen.getByRole('region', { name: 'Itens desejados' });
  const list = within(wishes).getByRole('list');
  expect(within(list).getAllByRole('listitem')).toHaveLength(2);
  expect(within(list).getByText('Carros & Motos · Carrera')).toBeInTheDocument();
  expect(within(list).getByText('Azul')).toBeInTheDocument();
  expect(wishes.querySelectorAll('.app-surface')).toHaveLength(1);
});
