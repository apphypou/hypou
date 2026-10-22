import { act, fireEvent, screen } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";
import SwipeCard from "@/components/SwipeCard";
import { cdnFull, cdnThumb } from "@/lib/imageUrl";
import { renderWithProviders } from "./helpers/renderWithProviders";

const media = vi.hoisted(() => ({
  preload: vi.fn<(src: string | null | undefined) => Promise<void>>(),
  decoded: vi.fn<(src: string | null | undefined) => HTMLImageElement | undefined>(),
}));
vi.mock("@/hooks/useRatings", () => ({ useUserRating: () => ({ data: null }) }));
vi.mock("@/lib/haptics", () => ({ haptic: vi.fn() }));
vi.mock("@/lib/mediaPreload", () => ({
  preloadImage: media.preload,
  preloadVideo: () => Promise.resolve(),
  getDecodedImage: media.decoded,
}));

const base = "https://storage.example.test/functions/v1/item-media/item-images/owner/item";
const images = ["a", "b", "c"].map((name) => ({ image_url: `${base}/${name}.jpg` }));
const item = { id: "gallery-first-pass", name: "Câmera", category: "Eletrônicos", item_images: images, item_videos: [] };

beforeEach(() => {
  media.preload.mockReset().mockResolvedValue(undefined);
  media.decoded.mockReset().mockReturnValue(undefined);
});

it("selects the next photo immediately, shows its preview, and sharpens it after the full download", async () => {
  let finishFull!: () => void;
  const full = cdnFull(images[1].image_url);
  media.preload.mockImplementation((src) => src === full
    ? new Promise<void>((resolve) => { finishFull = resolve; })
    : Promise.resolve());
  const { container } = renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()} />);
  const original = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;

  fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));

  expect(screen.getByRole("button", { name: /2 de 3/ })).toBeTruthy();
  expect(original.isConnected).toBe(true);
  const preview = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
  expect(preview.src).toBe(cdnThumb(images[1].image_url));
  fireEvent.load(preview);
  expect(preview.style.opacity).toBe("1");

  media.decoded.mockImplementation((src) => src === full
    ? { src: "data:image/jpeg;base64,cGhvdG8=", naturalWidth: 1080, naturalHeight: 1080 } as HTMLImageElement
    : undefined);
  await act(async () => finishFull());
  expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toBe("data:image/jpeg;base64,cGhvdG8=");
});

it("prepares every gallery preview while the active card is visible", () => {
  const gallery = ["a", "b", "c", "d", "e", "f"].map((name) => ({ image_url: `${base}/${name}.jpg` }));
  renderWithProviders(<SwipeCard item={{ ...item, item_images: gallery }} onSwipeComplete={vi.fn()} />);

  expect(media.preload).toHaveBeenCalledWith(cdnThumb(gallery[1].image_url), "anonymous", "high");
  for (const image of gallery.slice(2)) {
    expect(media.preload).toHaveBeenCalledWith(cdnThumb(image.image_url), "anonymous", "low");
  }
});
