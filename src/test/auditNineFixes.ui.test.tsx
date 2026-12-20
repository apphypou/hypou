import type { ReactNode } from "react";
import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
const state=vi.hoisted(()=>({
  item:{id:"item",user_id:"owner",name:"Celular",description:"Usado em bom estado",market_value:10000,stock_quantity:1,category:"Celulares",condition:"used",location:"São Paulo",margin_up:15,margin_down:10,status:"active",
    item_videos:[{id:"video",video_url:"/v.mp4",thumbnail_url:null}],
    item_images:[{id:"photo-1",image_url:"/a.jpg",position:0},{id:"photo-2",image_url:"/b.jpg",position:1}]},
  videoPreviewFailed:false,retryVideoPreview:vi.fn(),
  detailFetching:false,detailFailed:false,detailPhotos:undefined as undefined | {id:string;image_url:string;position:number}[],
  remoteDetails:undefined as undefined | {name:string;stock_quantity:number;market_value:number},
  videos:[{id:"first"},{id:"second"}] as {id:string}[],
  refetchItems:vi.fn(async()=>{}),invalidate:vi.fn(),deleteImage:vi.fn(),deleteVideo:vi.fn(),uploadVideo:vi.fn(),moderate:vi.fn(),update:vi.fn(),navigate:vi.fn(),validatePrice:vi.fn(),
}));
vi.mock("@/hooks/useAuth",()=>({useAuth:()=>({user:{id:"owner"}})}));
vi.mock("react-router-dom",()=>({useNavigate:()=>state.navigate,useParams:()=>({itemId:"item"})}));
vi.mock("@tanstack/react-query",()=>({
  useQuery:({queryKey}:any)=>queryKey[0]==="item-edit-video-preview"
    ? {data:state.videoPreviewFailed?undefined:"/v.mp4",isError:state.videoPreviewFailed,refetch:state.retryVideoPreview}
    : queryKey[0]==="item-detail"
      ? {data:{...state.item,...state.remoteDetails,item_images:state.detailPhotos ?? state.item.item_images},isLoading:false,isFetching:state.detailFetching,isError:state.detailFailed}
      : {data:queryKey[0]==="item-edit-photo-previews"?new Map():state.videos,isLoading:false},
  useInfiniteQuery:()=>({data:state.videos,isLoading:false,hasNextPage:false,fetchNextPage:vi.fn(),isFetchingNextPage:false}),
  useQueryClient:()=>({refetchQueries:state.refetchItems,invalidateQueries:state.invalidate}),
}));
vi.mock("@/hooks/useRealtimeInvalidate",()=>({useRealtimeInvalidate:()=>{}}));
vi.mock("@/hooks/use-toast",()=>({useToast:()=>({toast:vi.fn()}),toast:vi.fn()}));
vi.mock("@/integrations/supabase/client",()=>({supabase:{from:()=>({select:()=>({eq:()=>({limit:async()=>({data:[{id:"video",video_url:"/v.mp4"}]})})})})}}));
vi.mock("@/services/itemService",()=>({
  getEditableItemById:vi.fn(),updateItem:state.update,deleteItemImage:state.deleteImage,moderateItem:state.moderate,uploadItemImage:vi.fn(),
  validateItemPrice:state.validatePrice,ItemModerationRejectedError:class extends Error{},
}));
vi.mock("@/services/videoService",()=>({deleteVideo:state.deleteVideo,uploadVideo:state.uploadVideo,fetchShortsFeed:vi.fn()}));
vi.mock("@/components/ScreenLayout",()=>({default:({children}: {children:ReactNode})=><div>{children}</div>}));
vi.mock("@/components/TradeRangeCard",()=>({default:()=>null}));
vi.mock("@/components/LocationSearch",()=>({default:()=>null}));
vi.mock("@/components/MediaViewerDialog",()=>({default:()=>null}));
vi.mock("@/components/media/FocalPointEditor",()=>({FocalPointEditor:()=>null}));
vi.mock("@/components/SelectItemDialog",()=>({default:()=>null}));
vi.mock("@/components/ShortCard",()=>({default:({video}:any)=><div data-testid="current-video">{video.id}</div>}));
vi.mock("framer-motion",()=>({
  AnimatePresence:({children}:any)=><>{children}</>,
  motion:{div:({children,className}:any)=><div className={className}>{children}</div>},
  useIsPresent:()=>true,
}));
import EditarItem from "@/pages/EditarItem";
import Shorts from "@/pages/Shorts";

describe("auditNineFixes editor and video feed",()=>{
  beforeEach(()=>{
    vi.clearAllMocks(); state.videoPreviewFailed=false; state.videos=[{id:"first"},{id:"second"}];
    state.detailFetching=false; state.detailFailed=false; state.detailPhotos=undefined; state.remoteDetails=undefined;
    state.refetchItems.mockReset().mockResolvedValue(undefined);
    state.moderate.mockResolvedValue({approved:true});
    state.validatePrice.mockResolvedValue({valid:true});
  });
  afterEach(cleanup);
  it("distinguishes an unavailable price query from an out-of-range price",async()=>{
    state.validatePrice.mockResolvedValue({valid:true,unavailable:true});
    const view=render(<EditarItem/>);
    await screen.findByRole("button",{name:"Remover vídeo"});
    fireEvent.change(screen.getByDisplayValue("Celular"), {target:{value:"Celular atualizado"}});
    fireEvent.click(screen.getByRole("button",{name:/Salvar Alterações/}));
    expect(await screen.findByText("Consulta de preço indisponível")).toBeInTheDocument();
    expect(screen.queryByText("Valor suspeito")).toBeNull();
    expect(state.update).not.toHaveBeenCalled();
    view.unmount();
    state.validatePrice.mockResolvedValue({valid:false,reason:"Fora da faixa",suggestedMin:100,suggestedMax:200});
    render(<EditarItem/>);
    await screen.findByRole("button",{name:"Remover vídeo"});
    fireEvent.change(screen.getByDisplayValue("Celular"), {target:{value:"Celular atualizado"}});
    fireEvent.click(screen.getByRole("button",{name:/Salvar Alterações/}));
    expect(await screen.findByText("Valor fora da faixa sugerida")).toBeInTheDocument();
    expect(screen.queryByText("Consulta de preço indisponível")).toBeNull();
  });
  it("saves a quantity-only edit without price AI or moderation",async()=>{
    render(<EditarItem/>);
    await screen.findByRole("button",{name:"Remover vídeo"});
    fireEvent.change(screen.getByRole("spinbutton"), {target:{value:"4"}});
    fireEvent.click(screen.getByRole("button",{name:/Salvar Alterações/}));
    await waitFor(()=>expect(state.update).toHaveBeenCalledWith("item",expect.objectContaining({stock_quantity:4})));
    expect(state.validatePrice).not.toHaveBeenCalled();expect(state.moderate).not.toHaveBeenCalled();
  });
  it("keeps the recorded video removable when its preview fails", async () => {
    state.videoPreviewFailed = true;
    render(<EditarItem />);
    expect(await screen.findByText("Não foi possível carregar a prévia do vídeo.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Remover vídeo" })).toBeEnabled();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(state.retryVideoPreview).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole("button", { name: "Remover vídeo" }));
    expect(state.deleteVideo).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: /Salvar Alterações/ }));
    await waitFor(() => expect(state.deleteVideo).toHaveBeenCalledWith("video", "/v.mp4"));
  });

  async function removeMedia(){
    await screen.findByRole("button",{name:"Remover vídeo"});
    fireEvent.click(screen.getAllByRole("button",{name:"Remover foto"})[0]);
    fireEvent.click(screen.getByRole("button",{name:"Remover vídeo"}));
  }
  it("leaving an unsaved edit preserves photo and video records",async()=>{
    const view=render(<EditarItem/>);
    await removeMedia(); view.unmount();
    expect(state.deleteImage).not.toHaveBeenCalled();
    expect(state.deleteVideo).not.toHaveBeenCalled();
    expect(state.update).not.toHaveBeenCalled();
  });
  it("saves staged removals and moderates only after saving",async()=>{
    render(<EditarItem/>); await removeMedia();
    expect(state.deleteImage).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button",{name:/Salvar Alterações/}));
    await waitFor(()=>expect(state.moderate).toHaveBeenCalledWith("item",true,expect.objectContaining({onPendingConfirmed:expect.any(Function)})));
    expect(state.deleteImage).toHaveBeenCalledWith("photo-1", "item", "owner");
    expect(state.deleteVideo).toHaveBeenCalledWith("video", "/v.mp4");
    expect(state.navigate).toHaveBeenCalledWith("/meu-perfil");
  });
  it("waits for fresh listing data before editing and rejects a failed read with stale cache", () => {
    state.detailFetching = true;
    const view = render(<EditarItem />);
    expect(screen.queryByRole("button", { name: "Remover foto" })).not.toBeInTheDocument();

    state.detailFetching = false;
    state.detailFailed = true;
    view.rerender(<EditarItem />);
    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar este anúncio.");
    expect(screen.queryByRole("button", { name: "Remover foto" })).not.toBeInTheDocument();

    state.detailFailed = false;
    state.detailPhotos = [state.item.item_images[1]];
    view.rerender(<EditarItem />);
    expect(screen.getAllByRole("button", { name: "Remover foto" })).toHaveLength(1);
    expect(screen.getByAltText("Foto")).toHaveAttribute("src", "/b.jpg");
  });
  it("recognizes a saved replacement video when a later photo removal fails", async () => {
    state.uploadVideo.mockResolvedValue({ videoId: "replacement", videoUrl: "/replacement.mp4" });
    state.deleteImage.mockRejectedValueOnce(new Error("Photo deletion unavailable"));
    const view = render(<EditarItem />);
    await removeMedia();
    const file = new File(["video"], "replacement.mp4", { type: "video/mp4" });
    fireEvent.change(view.container.querySelector('input[type="file"][accept="video/*"]:not([capture])')!, { target: { files: [file] } });

    fireEvent.click(screen.getByRole("button", { name: /Salvar Alterações/ }));
    expect(state.uploadVideo).not.toHaveBeenCalled();
    expect(state.deleteImage).not.toHaveBeenCalled();
    const preview = view.container.querySelector("video")!;
    Object.defineProperties(preview, {
      videoWidth: { value: 640 },
      videoHeight: { value: 360 },
    });
    fireEvent.loadedData(preview);
    fireEvent.click(screen.getByRole("button", { name: /Salvar Alterações/ }));
    await waitFor(() => expect(state.deleteImage).toHaveBeenCalledTimes(1));
    fireEvent.click(await screen.findByRole("button", { name: "Remover vídeo" }));
    fireEvent.click(screen.getByRole("button", { name: /Salvar Alterações/ }));
    await waitFor(() => expect(state.navigate).toHaveBeenCalledWith("/meu-perfil"));
    expect(state.uploadVideo).toHaveBeenCalledTimes(1);
    expect(state.uploadVideo.mock.calls[0][5]).toEqual({
      expectedVideoUrl: "/v.mp4",
      uploadId: expect.any(String),
    });
    expect(state.deleteVideo).toHaveBeenCalledWith("replacement", "/replacement.mp4");
  });

  it("retries moderation without deleting a photo that was already removed", async () => {
    state.moderate.mockRejectedValueOnce(new Error("Moderation temporarily unavailable"));
    render(<EditarItem />);
    fireEvent.click((await screen.findAllByRole("button", { name: "Remover foto" }))[0]);
    const save = screen.getByRole("button", { name: /Salvar Alterações/ });
    fireEvent.click(save);
    await waitFor(() => expect(state.moderate).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(save).toBeEnabled());
    expect(screen.getAllByRole("button", { name: "Remover foto" })).toHaveLength(1);

    fireEvent.click(save);
    await waitFor(() => expect(state.navigate).toHaveBeenCalledWith("/meu-perfil"));
    expect(state.deleteImage).toHaveBeenCalledExactlyOnceWith("photo-1", "item", "owner");
    expect(state.update).not.toHaveBeenCalled();
    expect(state.moderate).toHaveBeenCalledTimes(2);
  });

  it("saves only fields edited against the original form when item data refreshes", async () => {
    const view = render(<EditarItem />);
    const description = await screen.findByDisplayValue(state.item.description);
    fireEvent.change(description, { target: { value: "Descrição editada neste aparelho" } });
    state.remoteDetails = { name: "Nome remoto", stock_quantity: 2, market_value: 13000 };
    view.rerender(<EditarItem />);

    expect(description).toHaveValue("Descrição editada neste aparelho");
    fireEvent.click(screen.getByRole("button", { name: /Salvar Alterações/ }));
    await waitFor(() => expect(state.update).toHaveBeenCalledExactlyOnceWith("item", {
      description: "Descrição editada neste aparelho",
    }));
  });

  it.each([false,true])("resumes only after the pending transition was confirmed (%s)", async confirmed => {
    state.moderate.mockImplementationOnce(async (_id, _consent, options) => {
      if (confirmed) options?.onPendingConfirmed?.();
      throw new Error("Response unavailable");
    });
    render(<EditarItem />);
    fireEvent.click((await screen.findAllByRole("button", { name: "Remover foto" }))[0]);
    const save = screen.getByRole("button", { name: /Salvar Alterações/ });
    fireEvent.click(save);
    await waitFor(() => expect(state.moderate).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(save).toBeEnabled());
    fireEvent.click(save);
    await waitFor(() => expect(state.navigate).toHaveBeenCalledWith("/meu-perfil"));
    const options = state.moderate.mock.calls[1][2];
    expect(options).toEqual({ ownerId: "owner", resume: confirmed, onPendingConfirmed: expect.any(Function) });
  });

  it("reuses a pending revision when reopening an unchanged listing", async () => {
    const original = state.item;
    state.item = { ...original, status: "pending_moderation" };
    try {
      render(<EditarItem />);
      await screen.findAllByRole("button", { name: "Remover foto" });
      fireEvent.click(screen.getByRole("button", { name: /Salvar Alterações/ }));
      await waitFor(() => expect(state.navigate).toHaveBeenCalledWith("/meu-perfil"));
      expect(state.update).not.toHaveBeenCalled();
      expect(state.validatePrice).not.toHaveBeenCalled();
      expect(state.moderate).toHaveBeenCalledExactlyOnceWith("item", true, { ownerId: "owner", resume: true, onPendingConfirmed: expect.any(Function) });
    } finally {
      state.item = original;
    }
  });

  it("finishes an acknowledged save even when the Profile list cannot refresh", async () => {
    state.refetchItems.mockReturnValueOnce(new Promise(() => {}));
    render(<EditarItem />);
    await screen.findByRole("button", { name: "Remover vídeo" });
    fireEvent.change(screen.getByRole("spinbutton"), { target: { value: "4" } });
    fireEvent.click(screen.getByRole("button", { name: /Salvar Alterações/ }));
    await waitFor(() => expect(state.navigate).toHaveBeenCalledWith("/meu-perfil"));
    expect(state.update).toHaveBeenCalledWith("item", expect.objectContaining({ stock_quantity: 4 }));
    expect(state.invalidate).toHaveBeenCalledWith({ queryKey: ["my-items", "owner"], exact: true });
  });

  it("keeps staged removals visible after an item cache refresh",async()=>{
    const view=render(<EditarItem/>);await removeMedia();
    state.item={...state.item};view.rerender(<EditarItem/>);
    expect(screen.getAllByRole("button",{name:"Remover foto"})).toHaveLength(1);
    expect(screen.queryByRole("button",{name:"Remover vídeo"})).toBeNull();
    expect(state.deleteImage).not.toHaveBeenCalled();
  });
  it("keeps rendering a valid video when a refreshed list shrinks",async()=>{
    const view=render(<Shorts/>);
    const container=screen.getByTestId("current-video").parentElement!.parentElement!;
    fireEvent.wheel(container,{deltaY:100});
    expect(screen.getByTestId("current-video")).toHaveTextContent("second");
    state.videos=[{id:"first"}];
    await act(async()=>view.rerender(<Shorts/>));
    expect(screen.getByTestId("current-video")).toHaveTextContent("first");
  });
});
