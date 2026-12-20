import {act,cleanup,fireEvent,screen,waitFor} from '@testing-library/react';
import {forwardRef,type ReactNode} from 'react';import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import Explorar from '@/pages/Explorar';import {renderWithProviders} from './helpers/renderWithProviders';
const state=vi.hoisted(()=>({user:{id:'buyer'},read:vi.fn(),add:vi.fn(),remove:vi.fn(),toast:vi.fn()}));
const rows=[1,2].map(n=>({id:'item-'+n,user_id:'seller',name:'Produto '+n,category:'Eletrônicos',market_value:10000,item_images:[]}));
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:state.user})}));vi.mock('@/hooks/useRealtimeInvalidate',()=>({useRealtimeInvalidate:()=>{}}));vi.mock('@/hooks/use-toast',()=>({useToast:()=>({toast:state.toast})}));
vi.mock('@/components/ScreenLayout',()=>({default:({children}:{children:ReactNode})=><main>{children}</main>}));vi.mock('@/components/OnboardingTour',()=>({default:()=>null}));vi.mock('@/components/BottomNav',()=>({default:()=>null}));vi.mock('@/components/SelectItemDialog',()=>({default:()=>null}));
vi.mock('@/components/SwipeCard',()=>({default:forwardRef((props:any,_ref)=>props.standby?null:<button onClick={()=>props.onSwipeComplete('dislike')}>Pular {props.item.name}</button>)}));
vi.mock('@/services/exploreService',()=>({EXPLORE_PAGE_SIZE:30,getAvailableExploreIds:async(ids:string[])=>ids,getAdaptiveExploreItems:async()=>({items:rows,has_more:false,expanded:false,location_known:true})}));vi.mock('@/services/swipeService',()=>({createSwipe:async()=>{}}));
vi.mock('@/services/favoriteService',()=>({getFavoriteItemIds:state.read,addFavorite:state.add,removeFavorite:state.remove}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{from:()=>({select:()=>({eq:()=>({maybeSingle:async()=>({data:{onboarding_completed:true},error:null})})})})}}));
beforeEach(()=>{vi.clearAllMocks();localStorage.clear();sessionStorage.clear();state.user={id:'buyer'};state.read.mockReset().mockResolvedValue([]);state.add.mockReset().mockResolvedValue(undefined);state.remove.mockReset().mockResolvedValue(undefined);});afterEach(cleanup);
it('prevents a second write for the same item while its first request is pending',async()=>{
 let release!:()=>void;state.add.mockImplementation(()=>new Promise<void>(r=>{release=r}));const view=renderWithProviders(<Explorar/>);fireEvent.click(await screen.findByRole('button',{name:'Salvar item'}));await waitFor(()=>expect(state.add).toHaveBeenCalledTimes(1));
 const pending=await screen.findByRole('button',{name:'Remover dos itens salvos'});const disabled=pending.hasAttribute('disabled');fireEvent.click(pending);state.read.mockResolvedValue(["item-1"]);await act(async()=>release());
 expect(disabled).toBe(true);expect(state.remove).not.toHaveBeenCalled();expect(view.queryClient.getQueryData(['favorite-item-ids','buyer'])).toEqual(['item-1']);
});
it('permits a different card favorite while the previous card request is pending',async()=>{
 let release!:()=>void;state.add.mockImplementation((_user:string,id:string)=>id==='item-1'?new Promise<void>(r=>{release=r}):Promise.resolve());renderWithProviders(<Explorar/>);
 fireEvent.click(await screen.findByRole('button',{name:'Salvar item'}));await waitFor(()=>expect(state.add).toHaveBeenCalledTimes(1));fireEvent.click(screen.getByRole('button',{name:'Pular Produto 1'}));await screen.findByRole('button',{name:'Pular Produto 2'});
 const next=screen.getByRole('button',{name:'Salvar item'});expect(next).not.toBeDisabled();fireEvent.click(next);await waitFor(()=>expect(state.add).toHaveBeenCalledWith('buyer','item-2'));await act(async()=>release());
});
it("reconciles a successful save when a different card fails first", async () => {
  let failFirst!: (error: Error) => void;
  let finishSecond!: () => void;
  const saved: string[] = [];
  state.read.mockImplementation(async () => [...saved]);
  state.add.mockImplementation((_user: string, id: string) => new Promise<void>((resolve, reject) => {
    if (id === "item-1") failFirst = reject;
    else finishSecond = () => { saved.push(id); resolve(); };
  }));

  const view = renderWithProviders(<Explorar />);
  fireEvent.click(await screen.findByRole("button", { name: "Salvar item" }));
  await waitFor(() => expect(state.add).toHaveBeenCalledTimes(1));
  fireEvent.click(screen.getByRole("button", { name: "Pular Produto 1" }));
  await screen.findByRole("button", { name: "Pular Produto 2" });
  fireEvent.click(screen.getByRole("button", { name: "Salvar item" }));
  await waitFor(() => expect(state.add).toHaveBeenCalledTimes(2));

  await act(async () => failFirst(new Error("offline")));
  await act(async () => finishSecond());
  await waitFor(() => expect(view.queryClient.getQueryData(["favorite-item-ids", "buyer"])).toEqual(["item-2"]));
  expect(await screen.findByRole("button", { name: "Remover dos itens salvos" })).toBeEnabled();
});
it('waits for initial saved-state loading before allowing an authenticated toggle',async()=>{
 let release!:(ids:string[])=>void;state.read.mockReturnValue(new Promise(r=>{release=r}));renderWithProviders(<Explorar/>);const pending=await screen.findByRole('button',{name:'Salvar item'});const disabled=pending.hasAttribute('disabled');fireEvent.click(pending);await act(async()=>release(['item-1']));
 expect(disabled).toBe(true);expect(state.add).not.toHaveBeenCalled();expect(await screen.findByRole('button',{name:'Remover dos itens salvos'})).toBeEnabled();
});
it("retries an unknown favorite state without mutating an already saved item", async () => {
  state.read.mockRejectedValueOnce(new Error("offline")).mockResolvedValue(["item-1"]);
  renderWithProviders(<Explorar />);

  const retry = await screen.findByRole("button", { name: "Tentar carregar itens salvos novamente" });
  fireEvent.click(retry);
  expect(await screen.findByRole("button", { name: "Remover dos itens salvos" })).toBeEnabled();
  expect(state.read).toHaveBeenCalledTimes(2);
  expect(state.add).not.toHaveBeenCalled();
  expect(state.remove).not.toHaveBeenCalled();
});

it("removes a confirmed unsave from the saved list even if the list cannot refresh", async () => {
  state.read.mockResolvedValue(["item-1"]);
  state.remove.mockRejectedValueOnce(new Error("offline")).mockImplementationOnce(async () => {
    state.read.mockResolvedValue([]);
  });
  const { queryClient } = renderWithProviders(<Explorar />);
  const savedListKey = ["my-favorites", "buyer"];
  queryClient.setQueryDefaults(savedListKey, { gcTime: Infinity });
  queryClient.setQueryData(savedListKey, rows);
  const remove = await screen.findByRole("button", { name: "Remover dos itens salvos" });
  fireEvent.click(remove);
  await waitFor(() => expect(state.toast).toHaveBeenCalled());
  expect(queryClient.getQueryData(savedListKey)).toEqual(rows);

  const retry = await screen.findByRole("button", { name: "Remover dos itens salvos" });
  await waitFor(() => expect(retry).toBeEnabled());
  fireEvent.click(retry);
  await waitFor(() => expect(queryClient.getQueryData(savedListKey)).toEqual([rows[1]]));
  await expect(queryClient.fetchQuery({
    queryKey: savedListKey,
    queryFn: async () => { throw new Error("List unavailable"); },
  })).rejects.toThrow("List unavailable");
  expect(queryClient.getQueryData(savedListKey)).toEqual([rows[1]]);
});

it("adds a confirmed save to the cached list while preserving the other saved cards", async () => {
  let finishSave!: () => void;
  state.add.mockImplementation(() => new Promise<void>(resolve => { finishSave = resolve; }));
  const { queryClient } = renderWithProviders(<Explorar />);
  const savedListKey = ["my-favorites", "buyer"];
  queryClient.setQueryDefaults(savedListKey, { gcTime: Infinity });
  queryClient.setQueryData(savedListKey, [rows[1]]);

  fireEvent.click(await screen.findByRole("button", { name: "Salvar item" }));
  await waitFor(() => expect(state.add).toHaveBeenCalled());
  expect(queryClient.getQueryData(savedListKey)).toEqual([rows[1]]);

  state.read.mockResolvedValue(["item-1"]);
  await act(async () => finishSave());
  await waitFor(() => expect(queryClient.getQueryData(savedListKey)).toEqual(rows));
});
it('does not let an older in-flight refresh overwrite an optimistic save',async()=>{
 const view=renderWithProviders(<Explorar/>);await screen.findByRole('button',{name:'Salvar item'});await waitFor(()=>expect(state.read).toHaveBeenCalledTimes(1));let release!:(ids:string[])=>void;state.read.mockReturnValueOnce(new Promise(r=>{release=r}));
 state.add.mockImplementation(async () => { state.read.mockResolvedValue(["item-1"]); });
 let refresh!:Promise<void>;act(()=>{refresh=view.queryClient.refetchQueries({queryKey:['favorite-item-ids','buyer']});});await waitFor(()=>expect(state.read).toHaveBeenCalledTimes(2));fireEvent.click(screen.getByRole('button',{name:'Salvar item'}));await waitFor(()=>expect(state.add).toHaveBeenCalledTimes(1));await act(async()=>{release([]);await refresh;});
 await waitFor(()=>expect(view.queryClient.getQueryData(['favorite-item-ids','buyer'])).toEqual(['item-1']));
});
it('does not restore the previous account private favorite ids after a late failure',async()=>{
 state.read.mockImplementation(async(user:string)=>user==='buyer'?['item-1']:[]);let reject!:(e:Error)=>void;state.remove.mockReturnValue(new Promise((_r,j)=>{reject=j}));const view=renderWithProviders(<Explorar/>);fireEvent.click(await screen.findByRole('button',{name:'Remover dos itens salvos'}));await waitFor(()=>expect(state.remove).toHaveBeenCalledTimes(1));
 act(()=>{state.user={id:'other'};view.queryClient.clear();view.rerender(<Explorar/>);});await screen.findByRole('button',{name:'Salvar item'});await act(async()=>reject(new Error('Late failure')));
 expect(view.queryClient.getQueryState(['favorite-item-ids','buyer'])).toBeUndefined();expect(view.queryClient.getQueryData(['favorite-item-ids','other'])).toEqual([]);
});
it('keeps disabled search and showcase modes out of Explore while retaining interests', async()=>{
 renderWithProviders(<Explorar/>);
 await screen.findByRole('button',{name:'Salvar item'});
 expect(screen.queryByRole('button',{name:'Buscar itens'})).not.toBeInTheDocument();
 expect(screen.queryByRole('button',{name:'Ver vitrine em vídeo'})).not.toBeInTheDocument();
 expect(screen.getByRole('button',{name:'Configurar interesses'})).toBeEnabled();
});
