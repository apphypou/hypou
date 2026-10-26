import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { expect, it, vi } from 'vitest';
vi.mock('@/hooks/useRatings', () => ({ submitRating: vi.fn() }));
vi.mock('@/hooks/use-toast', () => ({ useToast: () => ({ toast: vi.fn() }) }));
import RatingDialog from '@/components/RatingDialog';
it('exposes a modal, focuses its controls and handles Escape used by native Android Back', async () => {
  const close = vi.fn();
  render(<QueryClientProvider client={new QueryClient()}><RatingDialog open onClose={close} matchId="match" raterId="viewer" ratedId="owner" ratedName="Pessoa" /></QueryClientProvider>);
  const dialog = screen.getByRole('dialog', { name: 'Avaliar Troca' });
  expect(dialog).toHaveAttribute('data-state', 'open');
  expect(dialog).toHaveAttribute('aria-describedby');
  await waitFor(() => expect(dialog.contains(document.activeElement)).toBe(true));
  fireEvent.keyDown(document, { key: 'Escape', bubbles: true });
  await waitFor(() => expect(close).toHaveBeenCalledOnce());
});
