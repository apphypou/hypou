import { beforeEach, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { getNativeSharedPathFromUrl } from "@/lib/sharedLinks";
import { buildPublicProfileUrl, shareContent } from "@/lib/share";
import SelectItemDialog from "@/components/SelectItemDialog";
import ProfileShareButton from "@/components/ProfileShareButton";
import { createProposal } from "@/services/matchService";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
const state=vi.hoisted(()=>({items:[] as any[],failed:false,toast:vi.fn()}));
vi.mock("@/hooks/useAuth",()=>({useAuth:()=>({user:{id:'buyer'}})}));
vi.mock("@/hooks/use-toast",()=>({useToast:()=>({toast:state.toast})}));
vi.mock("@/integrations/supabase/client",async()=>({supabase:(await import("./helpers/mockSupabase")).mockSupabaseClient}));
vi.mock("@/services/productAnalyticsService",()=>({trackProductEventSafely:vi.fn()}));
vi.mock("@/services/itemMediaService",()=>({resolveItemsMedia:vi.fn(async x=>x)}));
vi.mock("@/lib/share",async original=>({...await original<any>(),shareContent:vi.fn()}));
vi.mock("react-router-dom",()=>({useNavigate:()=>vi.fn()}));
vi.mock("@tanstack/react-query",()=>({useQuery:({queryKey}:any)=>queryKey[0]==='my-active-items'?{data:state.items,isLoading:false,isError:state.failed,refetch:vi.fn()}:{data:state.items.length}}));
vi.mock("@/components/ui/drawer",()=>({Drawer:({children}:any)=><div>{children}</div>,DrawerContent:({children}:any)=><div>{children}</div>,DrawerHeader:({children}:any)=><div>{children}</div>,DrawerTitle:({children}:any)=><h2>{children}</h2>,DrawerFooter:({children}:any)=><div>{children}</div>}));
beforeEach(()=>{vi.clearAllMocks();state.failed=false;state.items=[{id:'phone',name:'Celular',market_value:10000,available_quantity:4,category:'Celulares',item_images:[]}];});
it('selects identical units, recalculates value and sends the exact quantity contract',()=>{
 const confirm=vi.fn();render(<SelectItemDialog open onClose={vi.fn()} onConfirm={confirm} targetItemValue={30000} targetMarginDown={0}/>);
 fireEvent.click(screen.getByRole('button',{name:'Selecionar Celular'}));
 expect(screen.getByRole('button',{name:/Valor mínimo/})).toBeDisabled();
 fireEvent.change(screen.getByRole('spinbutton',{name:'Quantidade de Celular'}),{target:{value:'3'}});
 fireEvent.click(screen.getByRole('button',{name:'Enviar proposta'}));expect(confirm).toHaveBeenCalledWith(['phone'],0,{phone:3});
});
it('blocks excessive, fractional and empty units and reports inventory loading failures',()=>{
 const confirm=vi.fn();const view=render(<SelectItemDialog open onClose={vi.fn()} onConfirm={confirm}/>);
 fireEvent.click(screen.getByRole('button',{name:'Selecionar Celular'}));
 for(const value of ['5','1.5','']){fireEvent.change(screen.getByRole('spinbutton'),{target:{value}});expect(screen.getByRole('button',{name:'Enviar proposta'})).toBeDisabled();}
 expect(confirm).not.toHaveBeenCalled();view.unmount();state.failed=true;
 render(<SelectItemDialog open onClose={vi.fn()} onConfirm={confirm}/>);expect(screen.getByRole('alert')).toHaveTextContent('carregar seu estoque');
});
it('sends quantities with a receipt key and rejects invalid payloads before sending',async()=>{
 mockSupabaseClient.rpc.mockImplementationOnce(() => makeQueryBuilder('match-id'));
 await createProposal('buyer',['phone'],'target','owner',200,{phone:3});
 expect(mockSupabaseClient.rpc).toHaveBeenCalledWith('create_proposal_with_receipt',{p_request_id:expect.any(String),p_my_item_ids:['phone'],p_their_item_id:'target',p_cash_amount_cents:200,p_quantities:[3]});
 await expect(createProposal('buyer',['phone'],'target','owner',0,{phone:1.5})).rejects.toThrow('Quantidade inválida');
 expect(mockSupabaseClient.rpc).toHaveBeenCalledTimes(1);
});
it('shares my profile and someone else’s using a public link',async()=>{
 vi.mocked(shareContent).mockResolvedValue(undefined);
 const view=render(<ProfileShareButton userId="00000000-0000-4000-8000-000000000001" name="Ana" own/>);
 fireEvent.click(screen.getByRole('button',{name:'Compartilhar meu perfil'}));
 await waitFor(()=>expect(shareContent).toHaveBeenCalledWith(expect.objectContaining({text:'Veja meu perfil e meus itens no HYPOU.',url:'https://app.hypou.app/usuario/00000000-0000-4000-8000-000000000001'})));
 view.unmount();render(<ProfileShareButton userId="other" name="Bruno"/>);fireEvent.click(screen.getByRole('button',{name:'Compartilhar perfil'}));
 await waitFor(()=>expect(shareContent).toHaveBeenCalledWith(expect.objectContaining({text:'Veja o perfil de Bruno no HYPOU.'})));
});
it('routes only trusted profile links and preserves their exact destination',()=>{
 const id='00000000-0000-4000-8000-000000000001';
 expect(buildPublicProfileUrl(id)).toBe('https://app.hypou.app/usuario/'+id);
 for(const url of ['hypou://usuario/'+id,'https://app.hypou.app/usuario/'+id])expect(getNativeSharedPathFromUrl(url)).toBe('/usuario/'+id);
 for(const url of ['https://evil.test/usuario/'+id,'hypou://auth-callback/usuario/'+id,'hypou://usuario/not-valid','https://app.hypou.app/usuario/'+id+'/extra'])expect(getNativeSharedPathFromUrl(url)).toBeNull();
});
