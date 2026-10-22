import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import SwipeCard from "@/components/SwipeCard";
import { renderWithProviders } from "./helpers/renderWithProviders";
import { cdnBlur, cdnFull, cdnThumb } from "@/lib/imageUrl";
import { itemMediaHandler } from "../../supabase/functions/item-media/handler";

const media = vi.hoisted(() => ({ preload: vi.fn<() => Promise<void>>(), video: vi.fn<() => Promise<void>>() }));
vi.mock("@/hooks/useRatings", () => ({ useUserRating: () => ({ data: null }) }));
vi.mock("@/lib/haptics", () => ({ haptic: vi.fn() }));
vi.mock("@/lib/mediaPreload", () => ({ preloadImage: media.preload, preloadVideo: media.video, getDecodedImage: () => undefined }));
const item = { id: "gallery", name: "Câmera", category: "Eletrônicos", item_images: [{image_url:"/a.jpg"},{image_url:"/b.jpg"},{image_url:"/c.jpg"}], item_videos: [] };
const origin="https://storage.example.test";
const url=origin+"/functions/v1/item-media/item-images/00000000-0000-4000-8000-000000000001/00000000-0000-4000-8000-000000000002/photo.jpg";

beforeEach(()=>{media.preload.mockReset().mockResolvedValue(undefined);media.video.mockReset().mockResolvedValue(undefined);});
describe("smooth gallery acceptance",()=>{
 it("keeps the current photo without a blocking loading badge, with a delayed accessible indicator",async()=>{
  const {container}=renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()}/>);
  media.preload.mockImplementationOnce(()=>new Promise(()=>{}));
  fireEvent.click(screen.getByRole("button",{name:/Fotos do item:/}));
  expect(screen.queryByText("Carregando foto…")).toBeNull();
  expect(screen.queryByRole("status")).toBeNull();
  expect(container.querySelector<HTMLImageElement>(".swipe-media-outgoing")!.src).toContain("/a.jpg");
  expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.getAttribute("src")).toBe(cdnThumb("/b.jpg"));
  await waitFor(()=>expect(screen.getByRole("status")).toHaveAccessibleName("Carregando próxima foto"));
 });
 it("retains the outgoing photo until the incoming image is ready, then removes it after the transition",async()=>{
  const {container}=renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()}/>);
  const first=container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
  fireEvent.click(screen.getByRole("button",{name:/Fotos do item:/}));
  await waitFor(()=>expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/b.jpg"));
  expect(first.isConnected).toBe(true);
  const incoming=container.querySelector<HTMLImageElement>(".swipe-media-foreground")!;
  fireEvent.load(incoming);
  await waitFor(()=>expect(first.isConnected).toBe(false));
  expect(incoming.isConnected).toBe(true);
 });
 it("keeps the latest intent when image preparation finishes out of order",async()=>{
  const {container}=renderWithProviders(<SwipeCard item={item} onSwipeComplete={vi.fn()}/>);
  let second!:()=>void;let third!:()=>void;
  media.preload.mockImplementationOnce(()=>new Promise<void>(r=>{second=r;}));
  fireEvent.click(screen.getByRole("button",{name:/Fotos do item:/}));
  media.preload.mockImplementationOnce(()=>new Promise<void>(r=>{third=r;}));
  fireEvent.click(screen.getByRole("button",{name:/Fotos do item:/}));
  await act(async()=>third());await act(async()=>second());
  expect(container.querySelector<HTMLImageElement>(".swipe-media-foreground")!.src).toContain("/c.jpg");
 });
 it("does not fetch video frames speculatively while viewing photos",()=>{
  renderWithProviders(<SwipeCard item={{...item,item_videos:[{video_url:"/clip.mp4"}]}} onSwipeComplete={vi.fn()}/>);
  expect(media.video).not.toHaveBeenCalled();
 });
 it("requests bounded full and blur variants through the protected gateway",async()=>{
  expect(cdnFull(url)).not.toBe(cdnBlur(url));
  const sign=vi.fn(async()=>origin+"/signed");
  const handle=itemMediaHandler(origin,{isPublic:async()=>true,sign});
  for(const [source,width,quality] of [[cdnFull(url),1080,75],[cdnBlur(url),64,35]] as const){
   expect((await handle(new Request(source))).status).toBe(302);
   expect(sign).toHaveBeenLastCalledWith(expect.objectContaining({bucket:"item-images"}),120,{width,quality,resize:"contain"});
  }
 });
});
describe("gallery security negative controls",()=>{
 it("never signs a variant of inaccessible media",async()=>{
  const sign=vi.fn();const handle=itemMediaHandler(origin,{isPublic:async()=>false,sign});
  expect((await handle(new Request(cdnFull(url)))).status).toBe(404);
  expect(sign).not.toHaveBeenCalled();
 });
 it("rejects arbitrary transforms and unknown query parameters before signing",async()=>{
  const sign=vi.fn();const handle=itemMediaHandler(origin,{isPublic:async()=>true,sign});
  for(const query of ["?variant=huge","?width=99999","?variant=full&token=x","?variant=full&variant=blur"]){
   expect((await handle(new Request(url+query))).status).toBe(404);
  }
  expect(sign).not.toHaveBeenCalled();
 });
});
