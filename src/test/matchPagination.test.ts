import { beforeEach, expect, it, vi } from "vitest";
const state = vi.hoisted(() => ({ rows: [] as any[], queries: [] as any[] }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { from: (table: string) => {
  const query: any = { orders: [], filters: [], max: 1000,
    select: () => query,
    abortSignal: () => query,
    or: (value: string) => { query.filters.push(["or", value]); return query; },
    eq: (column: string, value: string) => { query.filters.push(["eq", column, value]); return query; },
    not: (column: string, _op: string, value: string) => { query.filters.push(["not", column, value]); return query; },
    in: () => query,
    order: (column: string, options: unknown) => { query.orders.push([column, options]); return query; },
    limit: (limit: number) => { query.max = limit; return query; },
    then: (resolve: (value: unknown) => void) => {
      if (table !== "matches") return Promise.resolve({ data: [], error: null }).then(resolve);
      let rows = [...state.rows];
      for (const [op, column, value] of query.filters) {
        if (op === "eq") rows = rows.filter(row => row[column] === value);
        if (op === "not") rows = rows.filter(row => !value.slice(1, -1).split(",").includes(row[column]));
        if (op === "or" && column.startsWith("created_at.lt.")) {
          const [, time, id] = column.match(/^created_at\.lt\."([^"]+)".*id\.lt\."([^"]+)"\)$/) || [];
          rows = rows.filter(row => row.created_at < time || (row.created_at === time && row.id < id));
        }
      }
      for (const [column] of [...query.orders].reverse()) rows.sort((a,b) => b[column].localeCompare(a[column]));
      return Promise.resolve({ data: rows.slice(0, query.max), error: null }).then(resolve);
    },
  };
  if (table === "matches") state.queries.push(query);
  return query;
} } }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
import { getMatchesPage } from "@/services/matchService";
beforeEach(() => {
  state.queries = [];
  state.rows = Array.from({ length: 65 }, (_, index) => ({
    id: `00000000-0000-4000-8000-${String(index).padStart(12, "0")}`, created_at: "2026-10-01T00:00:00Z",
    user_a_id: "sender", user_b_id: "viewer", status: "proposal",
    item_a: null, item_b: { id: "item", status: "active", name: "Item", item_images: [] },
  }));
});
it("paginates matching timestamps without repeats or omissions and bounds each request", async () => {
  const first = await getMatchesPage("viewer");
  const second = await getMatchesPage("viewer", "all", first.next!);
  const third = await getMatchesPage("viewer", "all", second.next!);
  expect([first.items.length, second.items.length, third.items.length]).toEqual([30,30,5]);
  expect(third.next).toBeNull();
  const ids = [...first.items, ...second.items, ...third.items].map(item => item.id);
  expect(new Set(ids).size).toBe(65);
  expect(ids).toEqual(state.rows.map(row => row.id).reverse());
  expect(state.queries.every(query => query.max === 31)).toBe(true);
});
it("finds older received proposals even when many newer records belong to another filter", async () => {
  for (const row of state.rows.slice(10)) row.status = "completed";
  const page = await getMatchesPage("viewer", "received");
  expect(page.items).toHaveLength(10);
  expect(page.next).toBeNull();
});
it("does not shift the second page when a new proposal arrives", async () => {
  const first = await getMatchesPage("viewer");
  state.rows.push({ ...state.rows[0], id: "new", created_at: "2026-10-05T00:00:00Z" });
  const second = await getMatchesPage("viewer", "all", first.next!);
  expect(second.items[0].id).toBe(state.rows[34].id);
  expect(second.items.some(item => first.items.some(previous => previous.id === item.id))).toBe(false);
});
