import { afterEach, expect, it } from "vitest";
import { getDecodedImage, preloadImage } from "@/lib/mediaPreload";

const originalImage = globalThis.Image;
afterEach(() => { globalThis.Image = originalImage; });

it("keeps two ten-photo preview galleries decoded while still evicting older images", async () => {
  class MockImage {
    src = "";
    decode = () => Promise.resolve();
  }
  globalThis.Image = MockImage as unknown as typeof Image;
  const source = (index: number) => `https://cdn.example.test/photo-${index}.jpg?variant=thumb`;

  for (let index = 0; index < 20; index++) await preloadImage(source(index), "anonymous");
  expect(getDecodedImage(source(0), "anonymous")).toBeDefined();

  for (let index = 20; index < 33; index++) await preloadImage(source(index), "anonymous");
  expect(getDecodedImage(source(0), "anonymous")).toBeUndefined();
  expect(getDecodedImage(source(32), "anonymous")).toBeDefined();
});
