import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import { motionValue, type HTMLMotionProps, type PanInfo } from "framer-motion";
import type { ReactNode } from "react";
import { Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import SwipeCard from "@/components/SwipeCard";
import { renderWithProviders } from "../helpers/renderWithProviders";

const captured = vi.hoisted(() => ({ card: null as HTMLMotionProps<"div"> | null, backdrop: null as HTMLMotionProps<"div"> | null, animate: vi.fn() }));
const media = vi.hoisted(() => ({ preload: vi.fn<() => Promise<void>>(), decoded: vi.fn() }));
vi.mock("framer-motion", async () => {
  const actual = await vi.importActual<typeof import("framer-motion")>("framer-motion");
  const { forwardRef } = await import("react");
  return {
    ...actual,
    animate: captured.animate,
    motion: { span: actual.motion.span, button: actual.motion.button, div: forwardRef<HTMLDivElement, HTMLMotionProps<"div">>((props, ref) => {
      if (props.className?.includes("swipe-card-shell")) captured.card = props;
      if (props.className?.includes("swipe-card-backdrop")) captured.backdrop = props;
      return <div ref={ref} className={props.className}>{props.children as ReactNode}</div>;
    }) },
  };
});
vi.mock("@/hooks/useRatings", () => ({ useUserRating: () => ({ data: null }) }));
vi.mock("@/lib/haptics", () => ({ haptic: vi.fn() }));
vi.mock("@/lib/mediaPreload", () => ({ preloadImage: media.preload, preloadVideo: media.preload, getDecodedImage: media.decoded }));
vi.mock("@/components/SwipeCard/SwipeOverlays", () => ({ SwipeOverlays: () => null }));

const item = { id: "one", name: "Câmera", category: "Eletrônicos", item_images: [], item_videos: [] };
const release = (offset: number, velocity: number, offsetY = 0, velocityY = 0) => {
  act(() => {
    (captured.card!.style!.x as ReturnType<typeof motionValue<number>>).set(offset);
    (captured.card!.style!.y as ReturnType<typeof motionValue<number>>).set(offsetY);
    captured.card!.onDragEnd!({} as PointerEvent, { offset: { x: offset, y: offsetY }, velocity: { x: velocity, y: velocityY } } as PanInfo);
  });
};

describe("SwipeCard motion", () => {
  beforeEach(() => {
    captured.animate.mockReset();
    media.preload.mockReset().mockResolvedValue(undefined);
    media.decoded.mockReset();
  });

  it("anchors a moving pinch to the fitted photo instead of the card center", () => {
    const { container } = renderWithProviders(<SwipeCard item={{ ...item, item_images: [{ image_url: "/pinch.jpg" }] }} onSwipeComplete={vi.fn()} />);
    const image = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
    const frame = image.parentElement!;
    vi.spyOn(frame, "getBoundingClientRect").mockReturnValue({ left: 70, top: 100, width: 300, height: 400 } as DOMRect);
    const stage = image.closest(".swipe-media-stage")!.parentElement!;
    const touch = (clientX: number, clientY: number) => ({ clientX, clientY });
    fireEvent.touchStart(stage, { touches: [touch(270, 300), touch(370, 300)] });
    fireEvent.touchMove(stage, { touches: [touch(235, 315), touch(435, 315)] });
    expect(image.style.transform).toBe("translate3d(-85px, 15px, 0) scale(2)");
    expect(captured.card!.drag).toBe(false);
  });

  it("reuses decoded backdrop bytes immediately when returning to Explore, even offline", () => {
    const source = "https://example.test/functions/v1/item-media/item-images/photo.jpg";
    media.decoded.mockImplementation((url: string) => url.includes("width=64") || url.includes("variant=blur")
      ? { src: "data:image/jpeg;base64,YmFja2dyb3VuZA==", naturalWidth: 64, naturalHeight: 64 } : undefined);
    media.preload.mockImplementation(() => new Promise<void>(() => {}));
    const card = <SwipeCard item={{ ...item, item_images: [{ image_url: source }] }} onSwipeComplete={vi.fn()} />;
    const first = renderWithProviders(card);
    first.unmount();
    const returned = renderWithProviders(card);
    const backgrounds = returned.container.querySelectorAll<HTMLImageElement>(".swipe-media-ambient");
    expect(backgrounds).toHaveLength(2);
    for (const image of backgrounds) expect(image.src).toBe("data:image/jpeg;base64,YmFja2dyb3VuZA==");
  });

  it("tracks x directly, without drag resistance, and returns short gestures", () => {
    renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()} />);
    expect(captured.card!.drag).toBe(true);
    expect(captured.card!.dragConstraints).toBeUndefined();
    expect(captured.card!.dragDirectionLock).toBeUndefined();
    release(32, 70);
    const [x, target, options] = captured.animate.mock.calls[0];
    expect(x.get()).toBe(32);
    expect(target).toBe(0);
    expect(options).toMatchObject({ type: "spring", velocity: 70, damping: 45 });
  });

  it.each([[130, 800, "like"], [-130, -900, "dislike"], [90, -700, "dislike"]])(
    "continues a release from %s px at %s px/s toward %s, completing once",
    (offset, velocity, direction) => {
      const complete = vi.fn();
      renderWithProviders(<SwipeCard item={item} onSwipeComplete={complete} />);
      release(Number(offset), Number(velocity));
      const [x, target, options] = captured.animate.mock.calls[0];
      expect(x.get()).toBe(offset);
      expect(Math.sign(target)).toBe(direction === "like" ? 1 : -1);
      expect(Math.abs(target)).toBeGreaterThan(window.innerWidth);
      expect(options.type).toBe("tween");
      expect(options.duration).toBeLessThanOrEqual(0.32);
      const initialSpeed = options.ease[1] / options.ease[0] * Math.abs(target - Number(offset)) / options.duration;
      expect(initialSpeed).toBeCloseTo(Math.max(0, Number(velocity) * Math.sign(target)));
      expect(captured.card!.transformTemplate).toBeUndefined();
      expect(complete).not.toHaveBeenCalled();
      fireEvent.click(screen.getByRole("button", { name: "Hypou" }));
      expect(captured.animate).toHaveBeenCalledTimes(2);
      options.onComplete();
      expect(complete).toHaveBeenCalledExactlyOnceWith(direction);
    },
  );

  it.each([["Hypou", 1], ["Flopou", -1]] as const)("sends %s to its own corner from rest", (button, sign) => {
    renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()} />);
    fireEvent.click(screen.getByRole("button", { name: button }));
    const [, target] = captured.animate.mock.calls[0];
    expect(Math.sign(target)).toBe(sign);
    expect(captured.animate.mock.calls[1][1]).toBeGreaterThan(0);
    expect(screen.getByRole("button", { name: button }).closest(".swipe-card-shell")).toBeNull();
  });

  it.each([[-800, -600], [800, -600], [-800, 600], [800, 600]])("follows release vector %s, %s", (vx, vy) => {
    renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()} />);
    release(Math.sign(vx) * 100, vx, 40, vy);
    const [, tx, options] = captured.animate.mock.calls[0];
    const [, ty, yOptions] = captured.animate.mock.calls[1];
    expect((ty - 40) / (tx - Math.sign(vx) * 100)).toBeCloseTo(vy / vx);
    expect(Math.sign(ty - 40)).toBe(Math.sign(vy));
    expect(yOptions.duration).toBe(options.duration);
  });

  it("returns a vertical-only gesture without voting", () => {
    const complete = vi.fn();
    renderWithProviders(<SwipeCard item={item} onSwipeComplete={complete} />);
    release(0, 0, -120, -800);
    expect(captured.animate.mock.calls[0][1]).toBe(0);
    expect(captured.animate.mock.calls[1][1]).toBe(0);
    expect(complete).not.toHaveBeenCalled();
  });

  it("promotes the already mounted next image without replacing its DOM node", () => {
    const next = { ...item, id: "two", name: "Bicicleta", item_images: [{ image_url: "/bike.png" }] };
    const progress = motionValue(100);
    const complete = vi.fn();
    const { container, rerender } = renderWithProviders(<>
      <SwipeCard key={next.id} item={next} standby revealMotionX={progress} onSwipeComplete={complete} />
      <SwipeCard key={item.id} item={item} onSwipeComplete={complete} />
    </>);
    const readyImage = container.querySelector("img.swipe-media-foreground");
    rerender(<SwipeCard key={next.id} item={next} onSwipeComplete={complete} />);
    expect(container.querySelector("img.swipe-media-foreground")).toBe(readyImage);
    expect(captured.card!.drag).toBe(true);
  });

  it("crossfades the stationary backdrop during dragging and reverses on cancellation", async () => {
    const progress = motionValue(0);
    renderWithProviders(<SwipeCard item={{ ...item, item_images: [{ image_url: "/camera.png" }] }} standby revealMotionX={progress} onSwipeComplete={vi.fn()} />);
    const opacity = captured.backdrop!.style!.opacity as ReturnType<typeof motionValue<number>>;
    expect(captured.backdrop!.style!.x).toBeUndefined();
    expect(opacity.get()).toBe(0);
    act(() => progress.set(80));
    await waitFor(() => expect(opacity.get()).toBeCloseTo(0.5));
    act(() => progress.set(160));
    await waitFor(() => expect(opacity.get()).toBe(1));
    act(() => progress.set(0));
    await waitFor(() => expect(opacity.get()).toBe(0));
  });

  it("keeps the first product image as the backdrop while gallery photos change", async () => {
    const galleryItem = {
      ...item,
      item_images: [{ image_url: "/first.jpg" }, { image_url: "/second.jpg" }],
    };
    const { container } = renderWithProviders(
      <SwipeCard item={galleryItem} onSwipeComplete={vi.fn()} />,
    );
    const backdrop = container.querySelector<HTMLImageElement>(".swipe-media-ambient")!;
    const foreground = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
    expect(backdrop.src).toContain("/first.jpg");
    expect(foreground.src).toContain("/first.jpg");
    expect(container.querySelectorAll(".swipe-media-ambient")).toHaveLength(2);

    fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
    await waitFor(() => expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/second.jpg"));

    expect(container.querySelector(".swipe-media-ambient")).toBe(backdrop);
    expect(backdrop.src).toContain("/first.jpg");
    expect(
      [...container.querySelectorAll<HTMLImageElement>(".swipe-media-ambient")]
        .every((image) => image.src.includes("/first.jpg")),
    ).toBe(true);
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/second.jpg");
    expect(screen.getByRole("button", { name: "Hypou" })).toBeVisible();
    expect(screen.getByRole("button", { name: "Flopou" })).toBeVisible();
    expect(screen.getByRole("button", { name: "Ver detalhes do item" })).toBeVisible();
  });

  it("holds the current photo until decoded and ignores older rapid-tap requests", async () => {
    const { container } = renderWithProviders(<SwipeCard item={{ ...item, item_images: [
      { image_url: "/first.jpg" }, { image_url: "/second.jpg" }, { image_url: "/third.jpg" },
    ] }} onSwipeComplete={vi.fn()} />);
    let secondReady!: () => void;
    let thirdReady!: () => void;
    media.preload.mockImplementationOnce(() => new Promise<void>((resolve) => { secondReady = resolve; }));
    fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
    expect(container.querySelector<HTMLImageElement>(".swipe-media-outgoing")!.src).toContain("/first.jpg");
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/second.jpg");
    expect(screen.queryByRole("status")).toBeNull();
    media.preload.mockImplementationOnce(() => new Promise<void>((resolve) => { thirdReady = resolve; }));
    fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
    await act(async () => thirdReady());
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/third.jpg");
    await act(async () => secondReady());
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/third.jpg");
  });

  it("preserves the photo after failure and retries the requested slide", async () => {
    const { container } = renderWithProviders(<SwipeCard item={{ ...item, market_value: 190000000,
      item_images: [{ image_url: "/first.jpg" }, { image_url: "/second.jpg" }],
    }} onSwipeComplete={vi.fn()} />);
    media.preload.mockRejectedValueOnce(new Error("offline"));
    fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
    const retry = await screen.findByRole("button", { name: /Tentar novamente/ });
    expect(container.querySelector<HTMLImageElement>(".swipe-media-outgoing")!.src).toContain("/first.jpg");
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.style.opacity).toBe("0");
    expect(container.querySelector(".swipe-compact-price")!.textContent).toMatch(/1\.900\.000/);
    fireEvent.click(retry);
    await waitFor(() => expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/second.jpg"));
    expect(screen.queryByRole("button", { name: /Tentar novamente/ })).toBeNull();
  });

  it("centers gallery photos without moving the first-image backdrop", async () => {
    const { container } = renderWithProviders(<SwipeCard item={{ ...item,
      item_images: [{ image_url: "/first.jpg", focal_x: null, focal_y: null }, { image_url: "/second.jpg", focal_x: 25, focal_y: 70, focal_scale: 1.5 }],
    }} onSwipeComplete={vi.fn()} />);
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.style.objectPosition).toBe("50% 50%");
    fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
    await waitFor(() => expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/second.jpg"));
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.style.objectPosition).toBe("50% 50%");
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.style.transform).toContain("scale(1.5)");
    expect([...container.querySelectorAll<HTMLImageElement>(".swipe-media-ambient")].every((image) => image.src.endsWith("/first.jpg"))).toBe(true);
  });

  it("discards a pending gallery request when the product changes", async () => {
    const complete = vi.fn();
    const { container, rerender } = renderWithProviders(<SwipeCard item={{ ...item,
      item_images: [{ image_url: "/first.jpg" }, { image_url: "/second.jpg" }],
    }} onSwipeComplete={complete} />);
    let resolve!: () => void;
    media.preload.mockImplementationOnce(() => new Promise<void>((ready) => { resolve = ready; }));
    fireEvent.click(screen.getByRole("button", { name: /Fotos do item:/ }));
    rerender(<SwipeCard item={{ ...item, id: "replacement", item_images: [{ image_url: "/replacement.jpg" }] }} onSwipeComplete={complete} />);
    await act(async () => resolve());
    expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/replacement.jpg");
    expect(screen.queryByText("Carregando foto…")).toBeNull();
  });

  it("falls back from the tiny backdrop to the full image and then to the original", () => {
    const { container } = renderWithProviders(<SwipeCard item={{ ...item, item_images: [
      { image_url: "https://example.test/storage/v1/object/public/items/photo.jpg" },
    ] }} onSwipeComplete={vi.fn()} />);
    const background = container.querySelector<HTMLImageElement>(".swipe-media-ambient")!;
    expect(background.src).toContain("width=64");
    fireEvent.error(background);
    expect(background.src).toContain("width=1080");
    fireEvent.error(background);
    expect(background.src).toBe("https://example.test/storage/v1/object/public/items/photo.jpg");
    fireEvent.error(background);
    expect(background.src).toBe("https://example.test/storage/v1/object/public/items/photo.jpg");
  });

  it("uses one accessible gallery control and supports previous/next arrow keys", async () => {
    const { container } = renderWithProviders(<SwipeCard item={{ ...item, item_images: [
      { image_url: "/first.jpg" }, { image_url: "/second.jpg" },
    ] }} onSwipeComplete={vi.fn()} />);
    const gallery = screen.getByRole("button", { name: /Fotos do item: 1 de 2/ });
    expect(gallery.querySelector("button")).toBeNull();
    fireEvent.keyDown(gallery, { key: "ArrowRight" });
    await waitFor(() => expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/second.jpg"));
    expect(gallery).toHaveAccessibleName(/2 de 2/);
    fireEvent.keyDown(gallery, { key: "ArrowLeft" });
    await waitFor(() => expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/first.jpg"));
  });

  it("shows the first name without artificial ellipsis and exposes the details action", () => {
    renderWithProviders(<SwipeCard item={{ ...item, user_id: "evlyn", profiles: { display_name: "Evlyn Santos" } }} onSwipeComplete={vi.fn()} />);
    expect(screen.getByText("Evlyn")).toBeVisible();
    expect(screen.queryByText("Evlyn...")).toBeNull();
    expect(screen.getByText("Detalhes")).toBeVisible();
    expect(screen.getByText("Detalhes").compareDocumentPosition(screen.getByText(item.category)) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Ver detalhes do item" }));
    expect(screen.getByText("Recolher")).toBeVisible();
  });

  it("keeps the profile control outside the moving card and opens the current advertiser", () => {
    const onSwipeComplete = vi.fn();
    const current = { ...item, user_id: "evlyn", profiles: { display_name: "Evlyn Santos" } };
    const next = { ...item, id: "two", user_id: "ana", profiles: { user_id: "ana", display_name: "Ana Lima" } };
    const feed = (active: typeof current, standby: typeof current) => (
      <Routes>
        <Route path="/" element={
          <>
            <SwipeCard key={standby.id} item={standby} standby onSwipeComplete={onSwipeComplete} />
            <SwipeCard key={active.id} item={active} onSwipeComplete={onSwipeComplete} />
          </>
        } />
        <Route path="/usuario/evlyn" element={<h1>Perfil de Evlyn</h1>} />
      </Routes>
    );

    const { container, rerender } = renderWithProviders(feed(next, current));
    expect(screen.getByRole("button", { name: /Ana/ }).closest(".swipe-card-shell")).toBeNull();
    expect(screen.queryByRole("button", { name: /Evlyn/ })).toBeNull();

    rerender(feed(current, next));
    const profileButton = screen.getByRole("button", { name: /Evlyn/ });
    expect(profileButton.parentElement).toBe(container);
    expect(screen.queryByRole("button", { name: /Ana/ })).toBeNull();
    fireEvent.click(profileButton);
    expect(screen.getByRole("heading", { name: "Perfil de Evlyn" })).toBeVisible();
    expect(onSwipeComplete).not.toHaveBeenCalled();
  });

  it("retries failed video playback without closing the item details", async () => {
    const { container } = renderWithProviders(<SwipeCard item={{ ...item,
      item_images: [{ image_url: "/first.jpg" }],
      item_videos: [{ video_url: "/clip.mp4" }],
    }} onSwipeComplete={vi.fn()} />);
    fireEvent.click(screen.getByRole("button", { name: /Fotos do item: 1 de 2/ }));
    await waitFor(() => expect(container.querySelector("video")).not.toBeNull());
    const failedPlayer = container.querySelector("video");
    fireEvent.click(screen.getByRole("button", { name: "Ver detalhes do item" }));
    fireEvent.error(failedPlayer!);
    fireEvent.click(screen.getByRole("button", { name: /Tentar novamente/ }));
    await waitFor(() => expect(container.querySelector("video")).not.toBe(failedPlayer));
    expect(screen.getByRole("button", { name: "Recolher" })).toBeVisible();
    expect(screen.queryByRole("button", { name: /Tentar novamente/ })).toBeNull();
  });

  it("keeps the shadow fitted to the visible photo while the next aspect ratio loads", () => {
    vi.stubGlobal("ResizeObserver", class { observe() {} disconnect() {} });
    const width = vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockReturnValue(390);
    const height = vi.spyOn(HTMLElement.prototype, "clientHeight", "get").mockReturnValue(520);
    const info = vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockReturnValue(260);
    media.preload.mockImplementation(() => new Promise<void>(() => {}));
    try {
      const { container } = renderWithProviders(<SwipeCard item={{ ...item, item_images: [
        { image_url: "/portrait.jpg" }, { image_url: "/landscape.jpg" },
      ] }} onSwipeComplete={vi.fn()} />);
      const photo = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
      Object.defineProperties(photo, { complete: { value: true }, naturalWidth: { value: 800 }, naturalHeight: { value: 1000 } });
      fireEvent.load(photo);
      const frame = container.querySelector<HTMLElement>(".swipe-photo-depth")!;
      expect(frame.style.height).toBe("447.5px");
      fireEvent.keyDown(screen.getByRole("button", { name: /Fotos do item/ }), { key: "ArrowRight" });
      expect(container.querySelector(".swipe-media-outgoing")).not.toBeNull();
      expect(frame.style.height).toBe("447.5px");
      const next = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
      Object.defineProperties(next, { naturalWidth: { value: 1600 }, naturalHeight: { value: 900 } });
      fireEvent.load(next);
      expect(frame.style.height).toBe("201.375px");
      expect(next.style.opacity).toBe("1");
      fireEvent.keyDown(screen.getByRole("button", { name: /Fotos do item/ }), { key: "ArrowLeft" });
      expect(frame.style.height).toBe("447.5px");
    } finally {
      width.mockRestore(); height.mockRestore(); info.mockRestore(); vi.unstubAllGlobals();
    }
  });

  it("reserves the measured information height and refits photos when that height changes", () => {
    let infoHeight = 290;
    const resize: Array<() => void> = [];
    vi.stubGlobal("ResizeObserver", class {
      constructor(callback: () => void) { resize.push(callback); }
      observe() {}
      disconnect() {}
    });
    const width = vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockReturnValue(390);
    const height = vi.spyOn(HTMLElement.prototype, "clientHeight", "get").mockImplementation(function(this: HTMLElement) {
      return 874 - 59 - Number.parseFloat(this.style.bottom || "0");
    });
    const info = vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockImplementation(() => infoHeight);
    try {
      const { container, unmount } = renderWithProviders(<SwipeCard item={{ ...item, item_images: [{ image_url: "/portrait.jpg" }] }} onSwipeComplete={vi.fn()} />);
      const viewport = container.querySelector<HTMLElement>(".swipe-photo-viewport")!;
      const photo = container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
      Object.defineProperties(photo, { naturalWidth: { value: 800 }, naturalHeight: { value: 1000 } });
      fireEvent.load(photo);
      act(() => resize.forEach(callback => callback()));
      expect(viewport.style.bottom).toBe("298px");
      expect(photo.style.maskSize).toBe("358px 447.5px");
      const frame = container.querySelector<HTMLElement>(".swipe-photo-depth")!;
      expect(frame.style.left).toBe("16px");
      expect(Number.parseFloat(frame.style.top)).toBeGreaterThanOrEqual(12);
      expect(Number.parseFloat(frame.style.top) + Number.parseFloat(frame.style.height)).toBeLessThanOrEqual(505);

      infoHeight = 420;
      act(() => resize.forEach(callback => callback()));
      act(() => resize.forEach(callback => callback()));
      expect(viewport.style.bottom).toBe("428px");
      expect(photo.style.maskSize).toBe("358px 363px");
      expect(frame.style.height).toBe("363px");
      expect(frame.style.top).toBe("12px");
      expect(photo.style.objectFit).toBe("cover");
      unmount();
    } finally {
      width.mockRestore(); height.mockRestore(); info.mockRestore();
      vi.unstubAllGlobals();
    }
  });
});
