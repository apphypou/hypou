import { fireEvent, screen } from "@testing-library/react";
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
const gallery = ["a", "b", "c", "d", "e", "f"].map(name => ({ image_url: `${base}/${name}.jpg` }));
const item = { id: "gallery-zero-wait", name: "Câmera", category: "Eletrônicos", item_images: gallery, item_videos: [] };

beforeEach(() => {
  media.preload.mockReset().mockResolvedValue(undefined);
  media.decoded.mockReset().mockReturnValue(undefined);
});

it("reveals an already decoded next photo in the same tap without waiting for another load event", () => {
  const preview = "data:image/jpeg;base64,cHJldmlldw==";
  media.decoded.mockImplementation(src => src === cdnThumb(gallery[1].image_url)
    ? { src: preview, naturalWidth: 240, naturalHeight: 240 } as HTMLImageElement
    : undefined);
  media.preload.mockImplementation(src => src === cdnFull(gallery[1].image_url)
    ? new Promise<void>(() => undefined)
    : Promise.resolve());

  const { container } = renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()} />);
  fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));

  const incoming = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
  expect(incoming.src).toBe(preview);
  expect(incoming.style.opacity).toBe("1");
});

it("starts a preview for every photo of the active product, not only the first three", () => {
  renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()} />);

  for (const image of gallery.slice(1)) {
    expect(media.preload).toHaveBeenCalledWith(cdnThumb(image.image_url), "anonymous", expect.any(String));
  }
});
