import { cleanup, render, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import ProductRoutes from '@/routes/ProductRoutes';

vi.mock('@/pages/Explorar', () => ({ default: () => <h1>Explorar ativo</h1> }));
vi.mock('@/pages/Login', () => ({ default: () => <h1>Login</h1> }));
vi.mock('@/routes/adminRoutes', () => ({ adminRoutes: [] }));
vi.mock('@/components/ProtectedRoute', () => ({ default: ({ children }: { children: ReactNode }) => children }));
vi.mock('@/components/PageTransition', () => ({ default: ({ children }: { children: ReactNode }) => children }));
vi.mock('framer-motion', () => ({ AnimatePresence: ({ children }: { children: ReactNode }) => children }));
vi.mock('@/pages/Busca', () => ({ default: () => <h1>Pesquisa desativada</h1> }));
vi.mock('@/pages/Shorts', () => ({ default: () => <h1>Vitrine desativada</h1> }));

function Location() {
  const location = useLocation();
  return <output aria-label="Rota atual">{location.pathname}</output>;
}
afterEach(cleanup);
it.each(['/busca', '/shorts'])('redirects disabled mode %s to shared Explore without opening it', async (path) => {
  render(<MemoryRouter initialEntries={[path]}><ProductRoutes /><Location /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Explorar ativo' })).toBeInTheDocument();
  await waitFor(() => expect(screen.getByLabelText('Rota atual')).toHaveTextContent('/explorar'));
  expect(screen.queryByText('Pesquisa desativada')).not.toBeInTheDocument();
  expect(screen.queryByText('Vitrine desativada')).not.toBeInTheDocument();
});
