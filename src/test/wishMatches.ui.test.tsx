import { fireEvent, screen } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import WishMatches from "@/components/WishMatches";

vi.mock("@/services/wishlistService", () => ({
  getWishMatches: async () => ({total: 2, items: [
    {item_id:"a",name:"Câmera Canon",market_value:45000,location:"Recife"},
    {item_id:"b",name:"Câmera Sony",market_value:32000,location:"Natal"},
  ]}),
}));
it("opens a matched listing from Explorar without sending a proposal", async () => {
  const onSelect=vi.fn();
  renderWithProviders(<WishMatches userId="viewer" onSelect={onSelect} />);
  fireEvent.click(await screen.findByRole("button",{name:/2 matches realizados/i}));
  fireEvent.click(await screen.findByText("Câmera Sony"));
  expect(onSelect).toHaveBeenCalledWith("b");
});
