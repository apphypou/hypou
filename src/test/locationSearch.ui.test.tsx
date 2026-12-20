import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import LocationSearch from "@/components/LocationSearch";

function cityResponse(name: string) {
  return new Response(JSON.stringify({
    features: [{
      geometry: { coordinates: [-46.3, -23.4] },
      properties: {
        name,
        countrycode: "BR",
        osm_id: 1,
        osm_key: "place",
        osm_value: "city",
      },
    }],
  }));
}

describe("LocationSearch", () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("keeps only the results for the current text when an older lookup arrives later", async () => {
    let resolvePrevious!: (response: Response) => void;
    const request = vi.fn()
      .mockReturnValueOnce(new Promise<Response>(resolve => { resolvePrevious = resolve; }))
      .mockResolvedValueOnce(cityResponse("Curitiba"));
    vi.stubGlobal("fetch", request);
    render(<LocationSearch value="" onChange={() => {}} />);
    const input = screen.getByRole("textbox");

    fireEvent.change(input, { target: { value: "Recife" } });
    await act(async () => vi.advanceTimersByTimeAsync(300));
    fireEvent.change(input, { target: { value: "Curitiba" } });
    await act(async () => vi.advanceTimersByTimeAsync(300));
    expect(within(screen.getByRole("listbox")).getByText("Curitiba")).toBeVisible();

    await act(async () => resolvePrevious(cityResponse("Recife")));
    expect(within(screen.getByRole("listbox")).getByText("Curitiba")).toBeVisible();
    expect(screen.queryByText("Recife")).toBeNull();
  });

  it("keeps the suggestions closed after outside dismissal during a lookup", async () => {
    let resolveRequest!: (response: Response) => void;
    vi.stubGlobal("fetch", vi.fn(() => new Promise<Response>(resolve => { resolveRequest = resolve; })));
    render(<LocationSearch value="" onChange={() => {}} />);
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "Recife" } });
    await act(async () => vi.advanceTimersByTimeAsync(300));
    fireEvent.mouseDown(document.body);
    await act(async () => resolveRequest(cityResponse("Recife")));
    expect(screen.queryByRole("listbox")).toBeNull();
  });
});
