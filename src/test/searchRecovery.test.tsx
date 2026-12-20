import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";
import type { ReactNode } from "react";
import Busca from "@/pages/Busca";

const search = vi.hoisted(() => vi.fn());
vi.mock("@/services/searchService", () => ({ searchItems: search }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "qa" } }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: () => {} }));
vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <>{children}</> }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
let intersect: IntersectionObserverCallback | undefined;
beforeEach(() => {
  search.mockReset();
  intersect = undefined;
  vi.stubGlobal("IntersectionObserver", class {
    constructor(callback: IntersectionObserverCallback) { intersect = callback; }
    observe() {}
    disconnect() {}
  });
});
const items = Array.from({ length: 20 }, (_, i) => ({ id: String(i), name: `Camera QA ${i}`, market_value: 5000, item_images: [] }));
const open = () => render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
  <MemoryRouter><Busca /></MemoryRouter>
</QueryClientProvider>);
const searchFor = (query: string) => fireEvent.change(screen.getByPlaceholderText("Buscar itens..."), { target: { value: query } });

it("distinguishes a failed search from no results and retries the same query", async () => {
  search.mockRejectedValueOnce(new Error("offline")).mockResolvedValueOnce([items[0]]);
  open();
  searchFor("Camera");
  expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível carregar a busca");
  expect(screen.queryByText("Nenhum resultado")).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(await screen.findByText("Camera QA 0")).toBeInTheDocument();
  expect(search.mock.calls[1][1].query).toBe("Camera");
  expect(screen.getByRole("link", { name: /Camera QA 0/ })).toHaveAttribute("href", "/explorar?item=0");
});

it("preserves results on a failed next page and waits for explicit retry", async () => {
  search.mockResolvedValueOnce(items).mockRejectedValueOnce(new Error("offline")).mockResolvedValueOnce([{ ...items[0], id: "20", name: "Camera QA 20" }]);
  open();
  searchFor("Camera");
  await screen.findByText("Camera QA 0");
  await waitFor(() => expect(intersect).toBeTypeOf("function"));
  act(() => intersect?.([{ isIntersecting: true }] as IntersectionObserverEntry[], {} as IntersectionObserver));
  expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível carregar mais itens");
  expect(screen.getAllByRole("heading", { level: 3 })).toHaveLength(20);
  await new Promise(resolve => setTimeout(resolve, 30));
  expect(search).toHaveBeenCalledTimes(2);
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  await screen.findByText("Camera QA 20");
  expect(search.mock.calls[2][1].page).toBe(1);
  expect(screen.getAllByRole("heading", { level: 3 })).toHaveLength(21);
});

it("ignores an old page failure after the search changes", async () => {
  let rejectPage!: (error: Error) => void;
  search.mockResolvedValueOnce(items).mockImplementationOnce(() => new Promise((_, reject) => { rejectPage = reject; })).mockResolvedValueOnce([]);
  open(); searchFor("Camera"); await screen.findByText("Camera QA 0");
  await waitFor(() => expect(intersect).toBeTypeOf("function"));
  act(() => intersect?.([{ isIntersecting: true }] as IntersectionObserverEntry[], {} as IntersectionObserver));
  searchFor("Outro"); await waitFor(() => expect(search).toHaveBeenCalledTimes(3));
  await act(async () => rejectPage(new Error("old offline")));
  expect(await screen.findByText("Nenhum resultado")).toBeInTheDocument();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
});
