import { act, fireEvent, screen, waitFor } from '@testing-library/react';
import { forwardRef } from 'react';
import { Route, Routes, useNavigate } from 'react-router-dom';
import { afterEach, beforeEach, it, expect, vi } from 'vitest';
import Explorar from '@/pages/Explorar';
import { renderWithProviders } from './helpers/renderWithProviders';
const { load, swipe, itemLookup, availableIds } = vi.hoisted(() => ({ load: vi.fn(), swipe: vi.fn(), itemLookup: vi.fn(), availableIds: vi.fn(async (ids: string[]) => ids) }));
vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'buyer' } }) }));
vi.mock('@/hooks/useRealtimeInvalidate', () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock('@/hooks/use-toast', () => ({ useToast: () => ({ toast: vi.fn() }) }));
vi.mock('@/components/OnboardingTour', () => ({ default: () => null }));
vi.mock('@/components/BottomNav', () => ({ default: () => null }));
vi.mock('@/components/SelectItemDialog', () => ({ default: () => null }));
vi.mock('@/components/SwipeCard', () => ({ default: forwardRef((props: any, _ref) => props.standby ? null : <button onClick={() => props.onSwipeComplete('dislike')}>Pular {props.item.name}</button>) }));
vi.mock('@/services/exploreService', () => ({ EXPLORE_PAGE_SIZE: 30, getAdaptiveExploreItems: load, getAvailableExploreIds: availableIds }));
vi.mock('@/services/itemService', async original => ({ ...await original<object>(), getItemById: itemLookup }));
vi.mock('@/services/swipeService', () => ({ createSwipe: swipe }));
vi.mock('@/services/favoriteService', () => ({ getFavoriteItemIds: async () => [] }));
vi.mock('@/integrations/supabase/client', () => ({ supabase: { from: () => ({ select: () => ({ eq: () => ({ maybeSingle: async () => ({ data: { onboarding_completed: true }, error: null }) }) }) }) } }));
beforeEach(() => vi.stubGlobal("ResizeObserver", class { observe() {} unobserve() {} disconnect() {} }));
afterEach(() => vi.unstubAllGlobals());
it('loads every page before automatically replaying and keeps server filters', async () => {
 localStorage.clear();
 localStorage.setItem('hypou:explore-filters',JSON.stringify({categories:['Eletrônicos'],valueRange:[0,null]}));
 swipe.mockResolvedValue(undefined);
 const rows = (start: number, count: number) => Array.from({length:count},(_,n)=>({id:`id-${start+n}`,name:`Produto ${start+n}`,category:'Eletrônicos',market_value:10000,item_images:[]}));
 load.mockImplementation(async (_u, _f, excluded) => ({ items: excluded.length ? rows(6,2) : rows(1,5), has_more: !excluded.length, expanded: true, location_known: true }));
 renderWithProviders(<Explorar />);
 expect(await screen.findByText('Ampliamos a região para encontrar mais produtos.')).toBeInTheDocument();
 fireEvent.click(await screen.findByRole('button',{name:'Pular Produto 1'}));
 await waitFor(()=>expect(load).toHaveBeenCalledWith('buyer',{categories:['Eletrônicos'],valueRange:[0,null]},['id-1','id-2','id-3','id-4','id-5'],false,expect.any(AbortSignal)));
 for(let n=2;n<=7;n++) fireEvent.click(await screen.findByRole('button',{name:`Pular Produto ${n}`}));
 expect(await screen.findByRole('button',{name:'Pular Produto 1'})).toBeInTheDocument();
 await waitFor(()=>expect(load).toHaveBeenCalledWith('buyer',{categories:['Eletrônicos'],valueRange:[0,null]},[],true,expect.any(AbortSignal)));
 expect(screen.queryByText('Você já viu tudo!')).not.toBeInTheDocument();
});

it('automatically revisits historical swipes but stops when there are no eligible products', async () => {
 localStorage.clear(); load.mockClear();
 load.mockResolvedValue({items:[],has_more:false,expanded:false,location_known:true});
 renderWithProviders(<Explorar />);
 expect(await screen.findByText('Ainda não há itens por aqui')).toBeInTheDocument();
 await waitFor(()=>expect(load).toHaveBeenCalledWith('buyer',{categories:[],valueRange:[0,null]},[],true,expect.any(AbortSignal)));
 expect(load).toHaveBeenCalledTimes(2);
});

it("shows a connection failure instead of an empty marketplace until retry succeeds", async () => {
  localStorage.clear();
  load.mockReset();
  load.mockRejectedValueOnce(new Error("Offline")).mockResolvedValue({
    items: [{ id: "recovered", name: "Produto recuperado", category: "Eletrônicos", item_images: [] }],
    has_more: false, expanded: false, location_known: true,
  });
  renderWithProviders(<Explorar />);

  expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível carregar os produtos");
  expect(screen.queryByText("Ainda não há itens por aqui")).not.toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Cadastrar meu item" })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Ajustar filtros" }));
  expect(screen.getByRole("dialog", { name: "Configurar busca" })).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Aplicar" }));
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(await screen.findByRole("button", { name: "Pular Produto recuperado" })).toBeInTheDocument();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
});

it("lets the user edit filters from an empty result without clearing the price", async () => {
  localStorage.setItem("hypou:explore-filters", JSON.stringify({ categories: ["Livros"], valueRange: [15000, null] }));
  load.mockReset().mockResolvedValue({ items: [], has_more: false });
  renderWithProviders(<Explorar />);

  await screen.findByText("Ainda não há itens por aqui");
  fireEvent.click(screen.getByRole("button", { name: "Ajustar filtros" }));
  const books = screen.getByRole("button", { name: /Livros/ });
  expect(books).toHaveAttribute("aria-pressed", "true");
  fireEvent.click(books);
  fireEvent.click(screen.getByRole("button", { name: /Instrumentos/ }));
  fireEvent.click(screen.getByRole("button", { name: "Aplicar" }));

  await waitFor(() => expect(load).toHaveBeenCalledWith(
    "buyer", { categories: ["Instrumentos"], valueRange: [15000, null] }, [], expect.any(Boolean), expect.any(AbortSignal),
  ));
});

it("keeps a filter edit local until it is applied and discards it when closed", async () => {
  const saved = { categories: ["Instrumentos"], valueRange: [15000, null] };
  localStorage.setItem("hypou:explore-filters", JSON.stringify(saved));
  load.mockReset().mockResolvedValue({ items: [], has_more: false });
  renderWithProviders(<Explorar />);

  const adjust = await screen.findByRole("button", { name: "Ajustar filtros" });
  const persisted = localStorage.getItem("hypou:explore-filters");
  fireEvent.click(adjust);
  fireEvent.click(screen.getByRole("button", { name: /Livros/ }));
  expect(localStorage.getItem("hypou:explore-filters")).toBe(persisted);
  expect(load.mock.calls.every(([, filters]) => !filters.categories.includes("Livros"))).toBe(true);
  fireEvent.click(screen.getByRole("button", { name: "Fechar" }));

  fireEvent.click(screen.getByRole("button", { name: "Ajustar filtros" }));
  expect(screen.getByRole("button", { name: /Livros/ })).toHaveAttribute("aria-pressed", "false");
  fireEvent.click(screen.getByRole("button", { name: "Limpar" }));
  fireEvent.click(screen.getByRole("button", { name: "Aplicar" }));
  await waitFor(() => expect(load).toHaveBeenCalledWith(
    "buyer", { categories: [], valueRange: [0, null] }, [], expect.any(Boolean), expect.any(AbortSignal),
  ));
});

it("applies exact low prices and keeps an invalid range out of the feed", async () => {
  localStorage.clear();
  load.mockReset().mockResolvedValue({
    items: [{ id: "above-max", name: "Produto de R$ 50", category: "Livros", market_value: 5000, item_images: [] }],
    has_more: false,
  });
  renderWithProviders(<Explorar />);

  fireEvent.click(await screen.findByRole("button", { name: "Configurar interesses" }));
  const min = screen.getByRole("textbox", { name: "Mínimo" });
  const max = screen.getByRole("textbox", { name: "Máximo" });
  fireEvent.change(min, { target: { value: "5,50" } });
  fireEvent.change(max, { target: { value: "4,99" } });
  fireEvent.click(screen.getByRole("button", { name: "Aplicar" }));
  expect(screen.getByText("O máximo deve ser igual ou maior que o mínimo.")).toBeInTheDocument();
  expect(max).toHaveAttribute("aria-invalid", "true");
  expect(load.mock.calls.every(([, filters]) => filters.valueRange[1] === null)).toBe(true);

  fireEvent.change(max, { target: { value: "20,25" } });
  fireEvent.click(screen.getByRole("button", { name: "Aplicar" }));
  await waitFor(() => expect(load).toHaveBeenCalledWith(
    "buyer", { categories: [], valueRange: [550, 2025] }, [], expect.any(Boolean), expect.any(AbortSignal),
  ));
  expect(screen.queryByRole("button", { name: "Pular Produto de R$ 50" })).not.toBeInTheDocument();

  fireEvent.click(await screen.findByRole("button", { name: "Ajustar filtros" }));
  expect(screen.getByRole("textbox", { name: "Máximo" })).toHaveValue("20,25");
  fireEvent.click(screen.getByRole("button", { name: "Limpar" }));
  fireEvent.click(screen.getByRole("button", { name: "Aplicar" }));
  await waitFor(() => expect(JSON.parse(localStorage.getItem("hypou:explore-filters") ?? "{}").valueRange).toEqual([0, null]));
});

it("shows a retry for a link lookup failure instead of an unrelated item", async () => {
  localStorage.clear();
  load.mockResolvedValue({ items: [{ id: "other", name: "Outro item", item_images: [] }], has_more: false });
  itemLookup.mockRejectedValueOnce(new Error("Offline")).mockResolvedValueOnce({ id: "linked", name: "Item do link", item_images: [] });
  renderWithProviders(<Explorar />, { route: "/explorar?item=linked" });

  expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível abrir este anúncio");
  expect(screen.queryByRole("button", { name: "Pular Outro item" })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(await screen.findByRole("button", { name: "Pular Item do link" })).toBeInTheDocument();
});

it("offers a return to Explore when the linked item is unavailable", async () => {
  localStorage.clear();
  load.mockResolvedValue({ items: [{ id: "other", name: "Outro item", item_images: [] }], has_more: false });
  itemLookup.mockResolvedValueOnce(null);
  renderWithProviders(<Explorar />, { route: "/explorar?item=missing" });

  expect(await screen.findByRole("alert")).toHaveTextContent("Este anúncio não está mais disponível");
  expect(screen.queryByRole("button", { name: "Tentar novamente" })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Continuar explorando" }));
  expect(await screen.findByRole("button", { name: "Pular Outro item" })).toBeInTheDocument();
});

it("returns to the saved-items entry when a saved listing is unavailable", async () => {
  localStorage.clear();
  load.mockResolvedValue({ items: [], has_more: false });
  itemLookup.mockRejectedValueOnce(new Error("Offline")).mockResolvedValueOnce(null);
  function SavedItems() {
    const navigate = useNavigate();
    return <button onClick={() => navigate("/explorar?item=paused", { state: { fromSavedItems: true } })}>Abrir salvo</button>;
  }
  const { queryClient } = renderWithProviders(<Routes>
    <Route path="/meu-perfil" element={<SavedItems />} />
    <Route path="/explorar" element={<Explorar />} />
  </Routes>, { route: "/meu-perfil?aba=salvos" });
  const savedKey = ["my-favorites", "buyer"];
  const savedItems = [{ id: "paused" }, { id: "still-available" }];
  queryClient.setQueryDefaults(savedKey, { gcTime: Infinity });
  queryClient.setQueryData(savedKey, savedItems);

  fireEvent.click(screen.getByRole("button", { name: "Abrir salvo" }));
  expect(await screen.findByText("Não foi possível abrir este anúncio.")).toBeVisible();
  expect(queryClient.getQueryData(savedKey)).toEqual(savedItems);
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(await screen.findByText("Este anúncio não está mais disponível.")).toBeVisible();
  await waitFor(() => expect(queryClient.getQueryData(savedKey)).toEqual([savedItems[1]]));
  fireEvent.click(screen.getByRole("button", { name: "Voltar aos itens salvos" }));
  expect(screen.getByRole("button", { name: "Abrir salvo" })).toBeVisible();
});

it("opens a valid linked item while recommendations are still pending", async () => {
  localStorage.clear();
  load.mockReset().mockReturnValue(new Promise(() => {}));
  itemLookup.mockResolvedValueOnce({ id: "linked", name: "Anúncio independente", item_images: [] });
  renderWithProviders(<Explorar />, { route: "/explorar?item=linked" });

  expect(await screen.findByRole("button", { name: "Pular Anúncio independente" })).toBeInTheDocument();
});

it("offers retry for the next page while preserving the visible items", async () => {
  localStorage.clear();
  const items = Array.from({ length: 4 }, (_, i) => ({
    id: `page-one-${i}`, name: `Item inicial ${i}`, item_images: [],
  }));
  let nextReads = 0;
  load.mockReset().mockImplementation(async (_user, _filters, excluded) => {
    if (!excluded.length) return { items, has_more: true };
    if (++nextReads === 1) throw new Error("Page unavailable");
    return { items: [{ id: "page-two", name: "Item recuperado", item_images: [] }], has_more: false };
  });
  renderWithProviders(<Explorar />);

  const retry = await screen.findByRole("button", { name: "Tentar carregar mais itens" });
  expect(screen.getByRole("button", { name: "Pular Item inicial 0" })).toBeInTheDocument();
  fireEvent.click(retry);
  await waitFor(() => expect(screen.queryByRole("button", { name: "Tentar carregar mais itens" })).not.toBeInTheDocument());
  expect(nextReads).toBe(2);
  expect(screen.getByRole("button", { name: "Pular Item inicial 0" })).toBeInTheDocument();
});

it("drops an unavailable item when a prefetched page is refreshed", async () => {
  localStorage.clear();
  const initial = Array.from({ length: 4 }, (_, i) => ({
    id: `initial-${i}`, name: `Item inicial ${i}`, item_images: [],
  }));
  const removed = { id: "removed", name: "Item removido", item_images: [] };
  const available = { id: "available", name: "Item disponível", item_images: [] };
  let removedFromFeed = false;
  load.mockReset().mockImplementation(async (_user, _filters, excluded) => ({
    items: excluded.length ? (removedFromFeed ? [available] : [removed, available]) : initial,
    has_more: !excluded.length,
  }));
  const { queryClient } = renderWithProviders(<Explorar />);

  for (let i = 0; i < initial.length; i++) {
    fireEvent.click(await screen.findByRole("button", { name: `Pular Item inicial ${i}` }));
  }
  expect(await screen.findByRole("button", { name: "Pular Item removido" })).toBeInTheDocument();

  removedFromFeed = true;
  await act(async () => {
    await queryClient.refetchQueries({ queryKey: ["explore-items"], type: "active" });
  });
  expect(await screen.findByRole("button", { name: "Pular Item disponível" })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Pular Item removido" })).not.toBeInTheDocument();
});

it("drops an unavailable card from an earlier page when the active page refreshes", async () => {
  localStorage.clear();
  const initial = Array.from({ length: 4 }, (_, i) => ({
    id: `earlier-${i}`, name: `Anterior ${i}`, item_images: [],
  }));
  const next = { id: "newer", name: "Próxima página", item_images: [] };
  let unavailable = false;
  availableIds.mockImplementation(async ids => ids.filter(id => !unavailable || id !== initial[0].id));
  load.mockReset().mockImplementation(async (_user, _filters, excluded) => ({
    items: excluded.length ? [next] : initial,
    has_more: !excluded.length,
  }));
  const { queryClient } = renderWithProviders(<Explorar />);

  expect(await screen.findByRole("button", { name: "Pular Anterior 0" })).toBeInTheDocument();
  await waitFor(() => expect(load).toHaveBeenCalledTimes(2));
  unavailable = true;
  await act(async () => {
    await queryClient.refetchQueries({ queryKey: ["explore-items"], type: "active" });
  });
  expect(await screen.findByRole("button", { name: "Pular Anterior 1" })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Pular Anterior 0" })).not.toBeInTheDocument();
  availableIds.mockImplementation(async ids => ids);
});

it("refreshes a paused card while Explore stays open without a realtime event", async () => {
  localStorage.clear();
  const paused = { id: "soon-paused", name: "Anúncio pausado", item_images: [] };
  const available = { id: "still-active", name: "Anúncio ativo", item_images: [] };
  let pausedOnServer = false;
  availableIds.mockImplementation(async ids => ids.filter(id => !pausedOnServer || id !== paused.id));
  load.mockReset().mockImplementation(async () => ({
    items: pausedOnServer ? [available] : [paused, available],
    has_more: false,
  }));
  vi.useFakeTimers();
  try {
    renderWithProviders(<Explorar />);
    await act(() => vi.advanceTimersByTimeAsync(100));
    expect(screen.getByRole("button", { name: "Pular Anúncio pausado" })).toBeInTheDocument();

    pausedOnServer = true;
    await act(() => vi.advanceTimersByTimeAsync(30_100));
    await act(() => vi.advanceTimersByTimeAsync(100));
    expect(screen.getByRole("button", { name: "Pular Anúncio ativo" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Pular Anúncio pausado" })).not.toBeInTheDocument();
  } finally {
    vi.useRealTimers();
    availableIds.mockImplementation(async ids => ids);
  }
});

it("keeps the feed open when a shared item becomes unavailable after being skipped", async () => {
  localStorage.clear();
  load.mockReset().mockResolvedValue({
    items: [{ id: "regular", name: "Item do feed", item_images: [] }], has_more: false,
  });
  itemLookup.mockReset().mockResolvedValue({ id: "shared", name: "Item compartilhado", item_images: [] });
  const { queryClient } = renderWithProviders(<Explorar />, { route: "/explorar?item=shared" });

  fireEvent.click(await screen.findByRole("button", { name: "Pular Item compartilhado" }));
  expect(await screen.findByRole("button", { name: "Pular Item do feed" })).toBeInTheDocument();

  itemLookup.mockResolvedValue(null);
  await act(async () => {
    await queryClient.invalidateQueries({ queryKey: ["explore-focused-item", "shared"] });
  });
  expect(screen.getByRole("button", { name: "Pular Item do feed" })).toBeInTheDocument();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  expect(itemLookup).toHaveBeenCalledTimes(1);
});

it("rechecks a saved item before displaying it when opened again", async () => {
  localStorage.clear();
  load.mockReset().mockResolvedValue({ items: [], has_more: false });
  const item = { id: "saved", name: "Item salvo", item_images: [] };
  let finish!: (value: null) => void;
  itemLookup.mockReset().mockResolvedValueOnce(item).mockReturnValueOnce(new Promise(resolve => { finish = resolve; }));
  function SavedNavigation() {
    const navigate = useNavigate();
    return <button onClick={() => navigate("/explorar", { state: { focusedItem: item } })}>Abrir item salvo</button>;
  }
  renderWithProviders(<><SavedNavigation /><Explorar /></>);
  fireEvent.click(screen.getByRole("button", { name: "Abrir item salvo" }));
  expect(await screen.findByRole("button", { name: "Pular Item salvo" })).toBeInTheDocument();

  fireEvent.click(screen.getByRole("button", { name: "Abrir item salvo" }));
  expect(screen.queryByRole("button", { name: "Pular Item salvo" })).not.toBeInTheDocument();
  await act(async () => finish(null));
  expect(await screen.findByRole("alert")).toHaveTextContent("Este anúncio não está mais disponível.");
});

it("revalidates a saved item when browser Back restores the same history entry", async () => {
  localStorage.clear();
  load.mockReset().mockResolvedValue({ items: [], has_more: false });
  const item = { id: "saved", name: "Item salvo anterior", item_images: [] };
  let finish!: (value: null) => void;
  itemLookup.mockReset().mockResolvedValueOnce(item).mockReturnValueOnce(new Promise(resolve => { finish = resolve; }));
  function HistoryControls() {
    const navigate = useNavigate();
    return <>
      <button onClick={() => navigate("/explorar", { state: { focusedItem: item } })}>Abrir favorito</button>
      <button onClick={() => navigate("/meu-perfil")}>Perfil</button>
      <button onClick={() => navigate(-1)}>Voltar</button>
    </>;
  }
  renderWithProviders(<><HistoryControls /><Explorar /></>);
  fireEvent.click(screen.getByRole("button", { name: "Abrir favorito" }));
  expect(await screen.findByRole("button", { name: "Pular Item salvo anterior" })).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Perfil" }));
  fireEvent.click(screen.getByRole("button", { name: "Voltar" }));

  expect(screen.queryByRole("button", { name: "Pular Item salvo anterior" })).not.toBeInTheDocument();
  await act(async () => finish(null));
  expect(await screen.findByRole("alert")).toHaveTextContent("Este anúncio não está mais disponível.");
});

it("removes a shared card when availability confirms it was paused despite a failing detail endpoint", async () => {
  localStorage.clear();
  load.mockReset().mockResolvedValue({ items: [], has_more: false });
  itemLookup.mockReset().mockResolvedValueOnce({ id: "paused-link", name: "Anúncio do link", item_images: [] })
    .mockRejectedValue(new Error("Detail offline"));
  const { queryClient } = renderWithProviders(<Explorar />, { route: "/explorar?item=paused-link" });
  try {
    expect(await screen.findByRole("button", { name: "Pular Anúncio do link" })).toBeInTheDocument();
    availableIds.mockResolvedValue([]);
    await act(async () => {
      await queryClient.invalidateQueries({ queryKey: ["explore-card-availability", "buyer", "paused-link"] });
    });

    expect(await screen.findByRole("alert")).toHaveTextContent("Este anúncio não está mais disponível.");
    expect(screen.queryByRole("button", { name: "Pular Anúncio do link" })).not.toBeInTheDocument();
  } finally {
    availableIds.mockImplementation(async ids => ids);
  }
});

it("hides a confirmed paused feed card when refreshing the feed fails", async () => {
  localStorage.clear();
  const page = {
    items: [
      { id: "paused-feed", name: "Anúncio pausado no feed", item_images: [] },
      { id: "active-feed", name: "Anúncio seguinte", item_images: [] },
    ],
    has_more: false,
  };
  load.mockReset().mockResolvedValue(page);
  const { queryClient } = renderWithProviders(<Explorar />);
  try {
    expect(await screen.findByRole("button", { name: "Pular Anúncio pausado no feed" })).toBeInTheDocument();
    load.mockRejectedValue(new Error("Feed offline"));
    availableIds.mockImplementation(async ids => ids.filter(id => id !== "paused-feed"));
    await act(async () => {
      await queryClient.invalidateQueries({ queryKey: ["explore-card-availability", "buyer", "paused-feed"] });
    });

    expect(await screen.findByRole("button", { name: "Pular Anúncio seguinte" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Pular Anúncio pausado no feed" })).not.toBeInTheDocument();
    availableIds.mockImplementation(async ids => ids);
    load.mockResolvedValue(page);
    await act(async () => {
      await queryClient.invalidateQueries({ queryKey: ["explore-items", "buyer"] });
    });
    expect(await screen.findByRole("button", { name: "Pular Anúncio pausado no feed" })).toBeInTheDocument();
  } finally {
    availableIds.mockImplementation(async ids => ids);
  }
});
