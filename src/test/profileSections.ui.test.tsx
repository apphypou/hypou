import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { beforeEach, expect, it, vi } from 'vitest';

vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'viewer' } }) }));
const actions = vi.hoisted(() => ({ navigate: vi.fn(), block: vi.fn(), report: vi.fn() }));
vi.mock('react-router-dom', () => ({ useParams: () => ({ userId: 'owner' }), useNavigate: () => actions.navigate }));
vi.mock('@/services/reportService', () => ({ blockUser: actions.block, createReport: actions.report }));
const ratings = vi.hoisted(() => ({ summary: vi.fn(), list: vi.fn(), retrySummary: vi.fn(), readProfile: vi.fn() }));
vi.mock('@/hooks/useRatings', () => ({ useUserRating: ratings.summary, useUserRatingsList: ratings.list }));
vi.mock('@/services/wishlistService', () => ({ getProfileWishlist: async () => [
  { id: 'wish-1', name: 'Porsche 911', category: 'Carros & Motos', brand_model: 'Carrera', details: 'Azul' },
  { id: 'wish-2', name: 'Notebook', category: 'Eletrônicos' },
] }));
vi.mock('@/integrations/supabase/client', () => ({ supabase: { from: (table: string) => {
  const query = {
    select: () => query,
    eq: () => query,
    gt: () => query,
    single: ratings.readProfile,
    or: async () => ({ count: 0 }),
    order: async () => ({ data: table === 'items' ? [
      { id: 'item', name: 'Relógio', market_value: 20000, category: 'Moda', item_images: [] },
    ] : [] }),
  };
  return query;
} } }));
import PerfilUsuario from '@/pages/PerfilUsuario';

beforeEach(() => {
  actions.navigate.mockReset();
  actions.block.mockReset().mockResolvedValue(undefined);
  actions.report.mockReset();
  ratings.summary.mockReturnValue({ data: null });
  ratings.list.mockReturnValue({ data: [] });
  ratings.retrySummary.mockClear();
  ratings.readProfile.mockReset().mockResolvedValue({ data: { display_name: 'Pessoa' } });
});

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

it('keeps loaded reviews without presenting them as the total when the summary fails', async () => {
  ratings.summary.mockReturnValue({ data: undefined, isError: true, refetch: ratings.retrySummary });
  ratings.list.mockReturnValue({
    data: [{ id: 'rating-1', score: 5, comment: 'Troca concluída', created_at: '2026-11-16T00:00:00Z' }],
    hasNextPage: true,
  });
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><PerfilUsuario /></QueryClientProvider>);
  expect(await screen.findByText('Troca concluída')).toBeInTheDocument();
  expect(screen.queryByText('Sem avaliações')).not.toBeInTheDocument();
  expect(screen.queryByText('1 avaliação')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Tentar carregar resumo das avaliações' }));
  expect(ratings.retrySummary).toHaveBeenCalledTimes(1);
});

it('hides cached profile and listing data while revalidating access on reopening', async () => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30_000 } } });
  const profile = () => render(<QueryClientProvider client={client}><PerfilUsuario /></QueryClientProvider>);
  const initial = profile();
  await screen.findByText('Relógio');
  initial.unmount();

  let respond!: (result: { data: null; error: { code: string } }) => void;
  ratings.readProfile.mockImplementationOnce(() => new Promise(resolve => { respond = resolve; }));
  profile();
  expect(screen.queryByText('Pessoa')).not.toBeInTheDocument();
  expect(screen.queryByText('Relógio')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Compartilhar perfil' })).not.toBeInTheDocument();
  expect(ratings.readProfile).toHaveBeenCalledTimes(2);
  await act(async () => respond({ data: null, error: { code: 'PGRST116' } }));
  expect(await screen.findByText('Usuário não encontrado')).toBeInTheDocument();
});

it('removes the blocked profile and its listings before navigating back', async () => {
  let contentAtNavigation: boolean | undefined;
  actions.navigate.mockImplementation(() => {
    contentAtNavigation = !!screen.queryByText('Pessoa') || !!screen.queryByText('Relógio');
  });
  const client = new QueryClient();
  render(<QueryClientProvider client={client}><PerfilUsuario /></QueryClientProvider>);
  await screen.findByText('Relógio');
  fireEvent.keyDown(screen.getByRole('button', { name: 'Opções do perfil' }), { key: 'Enter' });
  fireEvent.click(await screen.findByRole('menuitem', { name: 'Bloquear' }));
  fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Bloquear' }));
  await waitFor(() => expect(actions.navigate).toHaveBeenCalledWith(-1));
  expect(actions.block).toHaveBeenCalledWith('viewer', 'owner');
  expect(contentAtNavigation).toBe(false);
  client.clear();
});

it('locks the report reason and details until the pending request completes', async () => {
  let rejectReport!: (error: Error) => void;
  actions.report.mockImplementationOnce(() => new Promise((_resolve, reject) => { rejectReport = reject; }));
  const client = new QueryClient();
  render(<QueryClientProvider client={client}><PerfilUsuario /></QueryClientProvider>);
  await screen.findByText('Pessoa');
  fireEvent.keyDown(screen.getByRole('button', { name: 'Opções do perfil' }), { key: 'Enter' });
  fireEvent.click(await screen.findByRole('menuitem', { name: 'Denunciar' }));
  const dialog = within(await screen.findByRole('dialog'));
  fireEvent.click(dialog.getByRole('button', { name: 'Assédio' }));
  const details = dialog.getByRole('textbox');
  fireEvent.change(details, { target: { value: 'Relato inicial' } });
  const submit = dialog.getByRole('button', { name: 'Enviar Denúncia' });
  fireEvent.click(submit);

  expect(actions.report).toHaveBeenCalledExactlyOnceWith('viewer', 'owner', 'Assédio', 'Relato inicial');
  expect(submit).toBeDisabled();
  expect(dialog.getByRole('button', { name: 'Golpe' })).toBeDisabled();
  expect(details).toBeDisabled();

  await act(async () => rejectReport(new Error('Conexão interrompida')));
  expect(submit).toBeEnabled();
  expect(dialog.getByRole('button', { name: 'Golpe' })).toBeEnabled();
  expect(details).toBeEnabled();
  expect(details).toHaveValue('Relato inicial');
  client.clear();
});
