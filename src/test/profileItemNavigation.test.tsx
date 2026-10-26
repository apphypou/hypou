import { fireEvent, render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { expect, it, vi } from 'vitest';

const navigate = vi.hoisted(() => vi.fn());

vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'viewer' } }) }));
vi.mock('react-router-dom', () => ({ useParams: () => ({ userId: 'owner' }), useNavigate: () => navigate }));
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

it('opens a profile listing through its accessible card using the existing explore item route', async () => {
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><PerfilUsuario /></QueryClientProvider>);
  const card = await screen.findByRole('button', { name: 'Ver anúncio: Relógio' });
  expect(card).toHaveAttribute('type', 'button');
  expect(within(card).getByText('R$ 200,00')).toBeInTheDocument();
  fireEvent.click(card);
  expect(navigate).toHaveBeenCalledExactlyOnceWith('/explorar?item=item');
});
