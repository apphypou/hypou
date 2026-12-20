import { webcrypto } from 'node:crypto';
import { act, cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { Link, Route, Routes } from 'react-router-dom';
import { Capacitor } from '@capacitor/core';
import NovoItem from '@/pages/NovoItem';
import EditarItem from '@/pages/EditarItem';
import { renderWithProviders } from './helpers/renderWithProviders';
const editor = vi.hoisted(() => ({ paused: false, preview: vi.fn(), create: vi.fn(), update: vi.fn(), photo: vi.fn(), moderate: vi.fn(), trimPhotos: vi.fn() }));
vi.mock('@/services/itemMediaService', async original => ({
  ...await original<typeof import('@/services/itemMediaService')>(),
  previewItemMediaUrls: (...args: unknown[]) => editor.preview(...args),
}));
vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'qa' } }) }));
vi.mock('@/services/itemService', async (original) => ({
  ...await original<typeof import('@/services/itemService')>(),
  createItem: editor.create, updateItem: editor.update, uploadItemImage: editor.photo,
  deleteItemImagesFromPosition: editor.trimPhotos, moderateItem: editor.moderate,
  validateItemPrice: async () => ({ valid: true }),
  getEditableItemById: async () => {
    return ({ id: 'item', user_id: 'qa', name: 'QA', market_value: 1000, category: 'Eletrônicos', condition: 'used', description: 'QA', location: 'São Paulo', stock_quantity: 1, reserved_quantity: 0, status: editor.paused ? 'paused' : 'active', item_images: editor.paused ? [{ id: 'photo', image_url: 'https://example.test/photo.jpg', position: 0 }] : [], item_videos: [] });
  },
}));
vi.mock('@/services/videoService', () => ({ deleteItemVideo: async () => undefined, uploadVideo: vi.fn() }));
beforeEach(() => {
  vi.resetAllMocks();
  localStorage.clear();
  editor.paused = false;
  editor.photo.mockResolvedValue({ id: 'photo', imageUrl: '/photo.jpg' });
});
beforeEach(() => vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} }));
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.restoreAllMocks(); });
it.each(['/novo-item', '/editar-item/item'])('protects an unsaved item draft when going back from %s', async (route) => {
  renderWithProviders(
    <Routes>
      <Route path="/meu-perfil" element={<Link to={route}>Abrir formulário</Link>} />
      <Route path="/novo-item" element={<NovoItem />} />
      <Route path="/editar-item/:itemId" element={<EditarItem />} />
    </Routes>,
    { route: '/meu-perfil' },
  );
  const open = () => fireEvent.click(screen.getByRole('link', { name: 'Abrir formulário' }));
  const description = () => screen.findByPlaceholderText('Detalhes sobre tempo de uso, acessórios inclusos, etc...');
  const goBack = () => fireEvent.click(screen.getByRole('button', { name: 'Voltar' }));
  open();
  await description();
  goBack();
  expect(await screen.findByRole('link', { name: 'Abrir formulário' })).toBeVisible();

  open();
  fireEvent.change(await description(), { target: { value: 'Rascunho que ainda não salvei' } });
  goBack();
  expect(await screen.findByRole('alertdialog')).toHaveTextContent('Descartar alterações?');
  fireEvent.click(screen.getByRole('button', { name: 'Continuar editando' }));
  expect(await description()).toHaveValue('Rascunho que ainda não salvei');
  goBack();
  fireEvent.click(screen.getByRole('button', { name: 'Descartar' }));
  expect(await screen.findByRole('link', { name: 'Abrir formulário' })).toBeVisible();
  expect(editor.create).not.toHaveBeenCalled();
  expect(editor.update).not.toHaveBeenCalled();
});

it.each(['/novo-item', '/editar-item/item'])('makes photo selection discoverable and opens camera/gallery actions at %s', async (route) => {
  renderWithProviders(<Routes><Route path="/novo-item" element={<NovoItem />} /><Route path="/editar-item/:itemId" element={<EditarItem />} /></Routes>, { route });
  const add = await screen.findByRole('button', { name: 'Adicionar fotos' });
  expect(screen.getByRole('button', { name: 'Voltar' })).toBeInTheDocument();
  fireEvent.click(add);
  expect(await screen.findByRole('dialog')).toHaveTextContent('Adicionar foto');
  expect(screen.getByRole('button', { name: /Tirar foto/ })).toBeEnabled();
  expect(screen.getByRole('button', { name: /Escolher da galeria/ })).toBeEnabled();
});

it.each(['/novo-item', '/editar-item/item'])('opens the Android file chooser for gallery photos at %s', async (route) => {
  vi.spyOn(Capacitor, 'getPlatform').mockReturnValue('android');
  vi.spyOn(Capacitor, 'isNativePlatform').mockReturnValue(true);
  const view = renderWithProviders(<Routes><Route path="/novo-item" element={<NovoItem />} /><Route path="/editar-item/:itemId" element={<EditarItem />} /></Routes>, { route });
  const add = await screen.findByRole('button', { name: 'Adicionar fotos' });
  const input = view.container.querySelector<HTMLInputElement>('input[accept="image/*"][multiple]')!;
  const open = vi.spyOn(input, 'click');
  fireEvent.click(add);
  fireEvent.click(await screen.findByRole('button', { name: /Escolher da galeria/ }));
  expect(open).toHaveBeenCalledOnce();
});

it.each(['/novo-item', '/editar-item/item'])('opens the Android file chooser for gallery videos at %s', async (route) => {
  vi.spyOn(Capacitor, 'getPlatform').mockReturnValue('android');
  vi.spyOn(Capacitor, 'isNativePlatform').mockReturnValue(true);
  const view = renderWithProviders(
    <Routes><Route path="/novo-item" element={<NovoItem />} /><Route path="/editar-item/:itemId" element={<EditarItem />} /></Routes>,
    { route },
  );
  const add = await screen.findByRole('button', { name: /Adicionar vídeo/ });
  const input = view.container.querySelector<HTMLInputElement>('input[accept="video/*"]:not([capture])')!;
  const open = vi.spyOn(input, 'click');
  fireEvent.click(add);
  fireEvent.click(await screen.findByRole('button', { name: /Escolher da galeria/ }));
  expect(open).toHaveBeenCalledOnce();
});

it('keeps the current video poster when the removed video finishes its thumbnail later', () => {
  const createElement = document.createElement.bind(document);
  const videos: HTMLVideoElement[] = [];
  vi.spyOn(document, 'createElement').mockImplementation((tag, options) => {
    const element = createElement(tag, options);
    if (element instanceof HTMLVideoElement) videos.push(element);
    return element;
  });
  vi.spyOn(HTMLMediaElement.prototype, 'load').mockImplementation(() => {});
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({ drawImage: vi.fn() } as unknown as CanvasRenderingContext2D);
  const toBlob = vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation(() => {});
  const createUrl = vi.spyOn(URL, 'createObjectURL')
    .mockReturnValueOnce('blob:first-preview')
    .mockReturnValueOnce('blob:second-preview')
    .mockReturnValueOnce('blob:second-poster')
    .mockReturnValue('blob:stale-poster');
  const revokeUrl = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
  const view = renderWithProviders(<NovoItem />, { route: '/novo-item' });
  const input = view.container.querySelector('input[accept="video/*"]:not([capture])')!;
  const select = (name: string) => {
    const previousVideoCount = videos.length;
    fireEvent.change(input, { target: { files: [new File(['video'], name, { type: 'video/mp4' })] } });
    const decoder = videos.slice(previousVideoCount).find(video => !video.isConnected && video.onseeked);
    expect(decoder).toBeDefined();
    fireEvent.seeked(decoder!);
  };
  const jpeg = new Blob(['poster'], { type: 'image/jpeg' });

  select('first.mp4');
  fireEvent.click(screen.getByRole('button', { name: 'Remover vídeo' }));
  select('second.mp4');
  expect(toBlob).toHaveBeenCalledTimes(2);
  const [finishFirst, finishSecond] = toBlob.mock.calls.map(([callback]) => callback);
  act(() => finishSecond(jpeg));
  act(() => finishFirst(jpeg));

  expect(view.container.querySelector('video')).toHaveAttribute('poster', 'blob:second-poster');
  expect(createUrl).toHaveBeenCalledTimes(3);
  view.unmount();
  expect(revokeUrl).toHaveBeenCalledWith('blob:first-preview');
  expect(revokeUrl).toHaveBeenCalledWith('blob:second-preview');
  expect(revokeUrl).toHaveBeenCalledWith('blob:second-poster');
});

it.each(['/novo-item', '/editar-item/item'])('clears a selected file with audio data but no video frame at %s', async (route) => {
  vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:audio-only');
  vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
  vi.spyOn(HTMLMediaElement.prototype, 'load').mockImplementation(() => {});
  const view = renderWithProviders(
    <Routes><Route path="/novo-item" element={<NovoItem />} /><Route path="/editar-item/:itemId" element={<EditarItem />} /></Routes>,
    { route },
  );
  await screen.findByRole('button', { name: /Adicionar vídeo/ });
  const input = view.container.querySelector('input[accept="video/*"]:not([capture])')!;
  fireEvent.change(input, { target: { files: [new File(['audio-only'], 'audio.mp4', { type: 'video/mp4' })] } });
  const video = view.container.querySelector('video')!;
  expect(video).toHaveAttribute('src', 'blob:audio-only');
  expect(screen.queryByText('Vídeo pronto')).not.toBeInTheDocument();
  fireEvent.loadedData(video);

  expect(view.container.querySelector('video')).toBeNull();
  expect(screen.getByRole('button', { name: /Adicionar vídeo/ })).toBeEnabled();
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:audio-only');
});

it('opens a populated paused-item editor while the image preview is pending', async () => {
  editor.paused = true;
  editor.preview.mockReturnValue(new Promise(() => {}));
  renderWithProviders(<Routes><Route path="/editar-item/:itemId" element={<EditarItem />} /></Routes>, { route: '/editar-item/item' });
  expect(await screen.findByPlaceholderText('Ex: iPhone 14 Pro Max 256GB')).toHaveValue('QA');
  expect(screen.getByRole('button', { name: 'Remover foto' })).toBeEnabled();
  expect(editor.preview).toHaveBeenCalled();
});

async function fillAndSubmitNewItem(photoBytes = 'photo', holdProfileRefresh = false, name = 'Celular de teste') {
  vi.stubGlobal("crypto", webcrypto);
  const view = renderWithProviders(
    <Routes>
      <Route path="/novo-item" element={<NovoItem />} />
      <Route path="/meu-perfil" element={<h1>Perfil</h1>} />
    </Routes>,
    { route: '/novo-item' },
  );
  if (holdProfileRefresh) {
    vi.spyOn(view.queryClient, 'refetchQueries').mockReturnValue(new Promise(() => {}));
  }
  fireEvent.change(screen.getByPlaceholderText('Ex: iPhone 14 Pro Max 256GB'), { target: { value: name } });
  fireEvent.change(screen.getByPlaceholderText('Detalhes sobre tempo de uso, acessórios inclusos, etc...'), { target: { value: 'Descrição de teste' } });
  fireEvent.change(screen.getByPlaceholderText('Cidade, Estado'), { target: { value: 'São Paulo' } });
  fireEvent.change(screen.getByPlaceholderText('R$ 0,00'), { target: { value: '10000' } });
  fireEvent.click(screen.getByRole('button', { name: 'Celulares' }));
  const input = view.container.querySelector('input[accept="image/*"]:not([capture])')!;
  fireEvent.change(input, { target: { files: [new File([photoBytes], 'photo.png', { type: 'image/png' })] } });
  fireEvent.click(await screen.findByRole('button', { name: 'Cancelar ajuste' }));
  fireEvent.click(screen.getByRole('button', { name: 'Cadastrar Item' }));
  return view;
}

it('retries the moderation request without rewriting an unchanged new listing or its photos', async () => {
  editor.create.mockResolvedValue({ id: 'created' });
  editor.photo.mockResolvedValue({ id: 'photo', imageUrl: '/photo.jpg' });
  editor.moderate.mockRejectedValueOnce(new Error('Response lost')).mockResolvedValueOnce({ queued: true });
  await fillAndSubmitNewItem();
  await waitFor(() => expect(editor.moderate).toHaveBeenCalledTimes(1));

  const retry = await screen.findByRole('button', { name: 'Cadastrar Item' });
  fireEvent.click(retry);
  await waitFor(() => expect(editor.moderate).toHaveBeenCalledTimes(2));
  expect(editor.create).toHaveBeenCalledTimes(1);
  expect(editor.update).not.toHaveBeenCalled();
  expect(editor.photo).toHaveBeenCalledTimes(1);
  expect(editor.trimPhotos).toHaveBeenCalledTimes(1);
});

it('reuses an unconfirmed creation identifier after the form is reopened', async () => {
  vi.stubGlobal('crypto', webcrypto);
  localStorage.clear();
  editor.create.mockReset().mockRejectedValueOnce(new Error('No receipt')).mockResolvedValueOnce({ id: 'created' });
  editor.moderate.mockReset().mockResolvedValue({ queued: true });
  const first = await fillAndSubmitNewItem();
  await waitFor(() => expect(editor.create).toHaveBeenCalledTimes(1));
  await screen.findByRole('button', { name: 'Cadastrar Item' });
  first.unmount();

  await fillAndSubmitNewItem();
  await waitFor(() => expect(editor.create).toHaveBeenCalledTimes(2));
  expect(editor.create.mock.calls[1][1]).toBe(editor.create.mock.calls[0][1]);
  await waitFor(() => expect(editor.moderate).toHaveBeenLastCalledWith('created', true, { ownerId: 'qa', resume: false }));
  expect(editor.photo).toHaveBeenCalledOnce();
});

// These scenarios mount the full form twice. Keep assertion waits short while
// allowing the two renders to finish under parallel suite load.
const reopenedFormTimeout = 15_000;

it('keeps the creation identifier until the new listing finishes its media and moderation steps', async () => {
  localStorage.clear();
  editor.create.mockReset().mockResolvedValue({ id: 'created' });
  editor.photo.mockReset().mockRejectedValueOnce(new Error('Upload interrupted'))
    .mockResolvedValueOnce({ id: 'photo', imageUrl: '/photo.jpg' });
  editor.moderate.mockReset().mockResolvedValue({ queued: true });

  const first = await fillAndSubmitNewItem();
  await waitFor(() => expect(editor.photo).toHaveBeenCalledTimes(1));
  await screen.findByRole('button', { name: 'Cadastrar Item' });
  first.unmount();

  await fillAndSubmitNewItem();
  await waitFor(() => expect(editor.moderate).toHaveBeenCalledWith('created', true, { ownerId: 'qa', resume: false }));
  expect(editor.create).toHaveBeenCalledTimes(2);
  expect(editor.create.mock.calls[1][1]).toBe(editor.create.mock.calls[0][1]);
  await waitFor(() => expect(Object.keys(localStorage).some(key => key.startsWith('hypou:item-create:'))).toBe(false));
}, reopenedFormTimeout);

it.each([false, true])('recovers a pending moderation after reopening and compares photo content (changed: %s)', async changed => {
  localStorage.clear();
  editor.create.mockReset().mockResolvedValueOnce({ id: 'created', recovered: false })
    .mockResolvedValueOnce({ id: 'created', recovered: true, status: 'pending_moderation' });
  editor.photo.mockReset().mockResolvedValue({ id: 'photo', imageUrl: '/photo.jpg' });
  editor.moderate.mockReset().mockRejectedValueOnce(new Error('Response lost'))
    .mockResolvedValueOnce({ queued: true });

  const first = await fillAndSubmitNewItem();
  await waitFor(() => expect(editor.moderate).toHaveBeenCalledTimes(1));
  await screen.findByRole('button', { name: 'Cadastrar Item' });
  first.unmount();

  await fillAndSubmitNewItem(changed ? 'other' : 'photo');
  await waitFor(() => expect(editor.moderate).toHaveBeenCalledTimes(2));
  expect(editor.photo).toHaveBeenCalledTimes(changed ? 2 : 1);
  expect(editor.update).toHaveBeenCalledTimes(changed ? 1 : 0);
}, reopenedFormTimeout);

it('returns to Profile after creating an item even when refreshing the list never resolves', async () => {
  localStorage.clear();
  editor.create.mockReset().mockResolvedValue({ id: 'created' });
  editor.photo.mockReset().mockResolvedValue({ id: 'photo', imageUrl: '/photo.jpg' });
  editor.moderate.mockReset().mockResolvedValue({ queued: true });
  await fillAndSubmitNewItem('photo', true);

  expect(await screen.findByRole('heading', { name: 'Perfil' })).toBeInTheDocument();
  expect(editor.moderate).toHaveBeenCalledWith('created', true, { ownerId: 'qa', resume: false });
});

it('resumes the same listing after changing its name and reopening during an upload retry', async () => {
  editor.create.mockResolvedValueOnce({ id: 'created' }).mockResolvedValueOnce({ id: 'created', recovered: true });
  editor.photo.mockRejectedValueOnce(new Error('Initial upload interrupted'))
    .mockRejectedValueOnce(new Error('Revised upload interrupted'));
  editor.moderate.mockResolvedValue({ queued: true });

  const first = await fillAndSubmitNewItem();
  await waitFor(() => expect(editor.photo).toHaveBeenCalledTimes(1));
  const retry = await screen.findByRole('button', { name: 'Cadastrar Item' });
  fireEvent.change(screen.getByPlaceholderText('Ex: iPhone 14 Pro Max 256GB'), { target: { value: 'Celular revisado' } });
  fireEvent.click(retry);
  await waitFor(() => expect(editor.photo).toHaveBeenCalledTimes(2));
  await screen.findByRole('button', { name: 'Cadastrar Item' });
  first.unmount();

  await fillAndSubmitNewItem('photo', false, 'Celular revisado');
  await screen.findByRole('heading', { name: 'Perfil' });
  expect(editor.create).toHaveBeenCalledTimes(2);
  expect(editor.create.mock.calls[1][1]).toBe(editor.create.mock.calls[0][1]);
  expect(Object.keys(localStorage).filter(key => key.startsWith('hypou:item-create:'))).toEqual([]);
});
