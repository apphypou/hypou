import { cleanup, fireEvent, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { Route, Routes } from 'react-router-dom';
import NovoItem from '@/pages/NovoItem';
import EditarItem from '@/pages/EditarItem';
import { renderWithProviders } from './helpers/renderWithProviders';
vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'qa' } }) }));
vi.mock('@/services/itemService', async (original) => ({
  ...await original<typeof import('@/services/itemService')>(),
  getItemById: async () => ({ id: 'item', user_id: 'qa', name: 'QA', market_value: 1000, category: 'Eletrônicos', condition: 'used', description: 'QA', location: 'São Paulo', stock_quantity: 1, reserved_quantity: 0, status: 'active', item_images: [], item_videos: [] }),
}));
beforeEach(() => vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} }));
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
it.each(['/novo-item', '/editar-item/item'])('makes photo selection discoverable and opens camera/gallery actions at %s', async (route) => {
  renderWithProviders(<Routes><Route path="/novo-item" element={<NovoItem />} /><Route path="/editar-item/:itemId" element={<EditarItem />} /></Routes>, { route });
  const add = await screen.findByRole('button', { name: 'Adicionar fotos' });
  expect(screen.getByRole('button', { name: 'Voltar' })).toBeInTheDocument();
  fireEvent.click(add);
  expect(await screen.findByRole('dialog')).toHaveTextContent('Adicionar foto');
  expect(screen.getByRole('button', { name: /Tirar foto/ })).toBeEnabled();
  expect(screen.getByRole('button', { name: /Escolher da galeria/ })).toBeEnabled();
});
