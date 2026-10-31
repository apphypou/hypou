import { fireEvent, screen, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import SwipeCard from "@/components/SwipeCard";
import { renderWithProviders } from "./helpers/renderWithProviders";

vi.mock("@/hooks/useRatings", () => ({ useUserRating: () => ({ data: null }) }));
vi.mock("@/lib/haptics", () => ({ haptic: vi.fn() }));
vi.mock("@/lib/mediaPreload", () => ({
  preloadImage: () => Promise.resolve(), preloadVideo: () => Promise.resolve(),
  getDecodedImage: () => undefined,
}));

it("preserves pinch and pan after a photo transition without changing photos or voting during zoom", async () => {
  const vote = vi.fn();
  const item = { id: "pinch", name: "Câmera", category: "Eletrônicos", item_images: [{ image_url: "/a.jpg" }, { image_url: "/b.jpg" }], item_videos: [] };
  const { container } = renderWithProviders(<SwipeCard item={item} onSwipeComplete={vote} />);
  fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
  await waitFor(() => expect(container.querySelector(".swipe-media-foreground")).toHaveAttribute("src", "/b.jpg"));
  const photo = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
  fireEvent.load(photo);
  await waitFor(() => expect(container.querySelector(".swipe-media-outgoing")).toBeNull());
  const stage = photo.closest<HTMLDivElement>(".touch-none")!;
  Object.defineProperties(stage, { clientWidth: { value: 390 }, clientHeight: { value: 700 } });
  vi.spyOn(photo.parentElement!, "getBoundingClientRect").mockReturnValue({ left: 0, top: 0, width: 390, height: 700 } as DOMRect);
  const original = photo.style.transform;
  fireEvent.touchStart(stage, { touches: [{ clientX: 100, clientY: 200 }, { clientX: 200, clientY: 200 }] });
  fireEvent.touchMove(stage, { touches: [{ clientX: 50, clientY: 200 }, { clientX: 250, clientY: 200 }] });
  expect(photo.style.transform).not.toBe(original);
  fireEvent.touchEnd(stage, { touches: [{ clientX: 100, clientY: 200 }] });
  fireEvent.touchMove(stage, { touches: [{ clientX: 130, clientY: 220 }] });
  expect(photo.style.transform).toContain("translate3d(75px, 170px, 0)");
  fireEvent.touchEnd(stage, { touches: [] });
  fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
  expect(photo).toHaveAttribute("src", "/b.jpg");
  expect(vote).not.toHaveBeenCalled();
  fireEvent.touchStart(stage, { touches: [{ clientX: 50, clientY: 200 }, { clientX: 250, clientY: 200 }] });
  fireEvent.touchMove(stage, { touches: [{ clientX: 100, clientY: 200 }, { clientX: 200, clientY: 200 }] });
  fireEvent.touchEnd(stage, { touches: [] });
  expect(photo.style.transform).toBe(original);
  fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
  await waitFor(() => expect(container.querySelector(".swipe-media-foreground")).toHaveAttribute("src", "/a.jpg"));
});
