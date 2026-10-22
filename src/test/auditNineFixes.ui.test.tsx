import type { ReactNode } from "react";
import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
const state=vi.hoisted(()=>({
  item:{id:"item",name:"Celular",description:"Usado em bom estado",market_value:10000,category:"Celulares",condition:"used",location:"São Paulo",margin_up:15,margin_down:10,status:"active",
    item_images:[{id:"photo-1",image_url:"/a.jpg",position:0},{id:"photo-2",image_url:"/b.jpg",position:1}]},
  videos:[{id:"first"},{id:"second"}] as {id:string}[],
  deleteImage:vi.fn(),deleteVideo:vi.fn(),moderate:vi.fn(),update:vi.fn(),navigate:vi.fn(),validatePrice:vi.fn(),
}));
vi.mock("@/hooks/useAuth",()=>({useAuth:()=>({user:{id:"owner"}})}));
vi.mock("react-router-dom",()=>({useNavigate:()=>state.navigate,useParams:()=>({itemId:"item"})}));
vi.mock("@tanstack/react-query",()=>({
  useQuery:({queryKey}:any)=>({data:queryKey[0]==="item-detail"?state.item:state.videos,isLoading:false}),
  useInfiniteQuery:()=>({data:state.videos,isLoading:false,hasNextPage:false,fetchNextPage:vi.fn(),isFetchingNextPage:false}),
  useQueryClient:()=>({refetchQueries:async()=>{},invalidateQueries:vi.fn()}),
}));
vi.mock("@/hooks/useRealtimeInvalidate",()=>({useRealtimeInvalidate:()=>{}}));
vi.mock("@/hooks/use-toast",()=>({useToast:()=>({toast:vi.fn()}),toast:vi.fn()}));
vi.mock("@/integrations/supabase/client",()=>({supabase:{from:()=>({select:()=>({eq:()=>({limit:async()=>({data:[{id:"video",video_url:"/v.mp4"}]})})})})}}));
vi.mock("@/services/itemService",()=>({
  getItemById:vi.fn(),updateItem:state.update,deleteItemImage:state.deleteImage,moderateItem:state.moderate,uploadItemImage:vi.fn(),
  nextItemImagePosition:(images:any[])=>Math.max(-1,...images.map(i=>i.position))+1,
  validateItemPrice:state.validatePrice,ItemModerationRejectedError:class extends Error{},
}));
vi.mock("@/services/videoService",()=>({deleteVideo:state.deleteVideo,uploadVideo:vi.fn(),fetchShortsFeed:vi.fn()}));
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
}));
import EditarItem from "@/pages/EditarItem";
import Shorts from "@/pages/Shorts";

describe("auditNineFixes editor and video feed",()=>{
  beforeEach(()=>{
    vi.clearAllMocks(); state.videos=[{id:"first"},{id:"second"}];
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
    await waitFor(()=>expect(state.moderate).toHaveBeenCalledWith("item",true));
    expect(state.deleteImage).toHaveBeenCalledWith("photo-1");
    expect(state.deleteVideo).toHaveBeenCalledWith("video");
    expect(state.navigate).toHaveBeenCalledWith("/meu-perfil");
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
