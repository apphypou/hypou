import {createRef} from 'react';
import {cleanup,fireEvent,render,screen} from '@testing-library/react';
import {afterEach,expect,it,vi} from 'vitest';
import {MessageList} from '@/pages/Conversa/MessageList';
import type{Message}from '@/services/messageService';
afterEach(()=>{cleanup();vi.unstubAllGlobals();});
const message:Message={id:'image',conversation_id:'chat',sender_id:'other',content:'Photo',message_type:'image',media_url:'http://127.0.0.1:55531/photo.png',read_at:null,created_at:'2026-10-22T00:00:00Z'};
function mount(){const ref=createRef<HTMLDivElement>();render(<MessageList ref={ref} messages={[message]} isLoading={false} currentUserId='me'/>);const box=ref.current!;let height=1000;let top=0;Object.defineProperty(box,'scrollTop',{configurable:true,get:()=>top,set:(value:number)=>{top=Math.max(0,Math.min(value,height-400))}});Object.defineProperty(box,'scrollHeight',{configurable:true,get:()=>height});Object.defineProperty(box,'clientHeight',{configurable:true,value:400});return{box,grow:()=>{height=1300}};}
it('keeps the latest content visible when a delayed image grows the list while already at the bottom',()=>{
 const view=mount();view.box.scrollTop=600;fireEvent.scroll(view.box);view.grow();fireEvent.load(screen.getByRole('img',{name:'Imagem'}));expect(view.box.scrollTop+view.box.clientHeight).toBe(view.box.scrollHeight);
});
it('does not pull a reader away from previous messages when media finishes loading',()=>{
 const view=mount();view.box.scrollTop=200;fireEvent.scroll(view.box);view.grow();fireEvent.load(screen.getByRole('img',{name:'Imagem'}));expect(view.box.scrollTop).toBe(200);
});

function keyboardViewport() {
 let resize!: () => void;
 const disconnect=vi.fn();
 vi.stubGlobal('ResizeObserver',class {constructor(callback:()=>void){resize=callback;}observe(){}disconnect=disconnect;});
 const view=mount();let viewport=400;
 Object.defineProperty(view.box,'clientHeight',{configurable:true,get:()=>viewport});
 Object.defineProperty(view.box,'scrollTop',{configurable:true,writable:true,value:600});
 fireEvent.scroll(view.box);
 return {...view,disconnect,shrink:()=>{viewport=200;resize?.();}};
}
it('keeps the last message visible when the keyboard shrinks the viewport',()=>{
 const view=keyboardViewport();view.shrink();
 expect(view.box.scrollTop+view.box.clientHeight).toBeGreaterThanOrEqual(view.box.scrollHeight);
 cleanup();expect(view.disconnect).toHaveBeenCalled();
});
it('preserves the position of someone reading older messages when the keyboard opens',()=>{
 const view=keyboardViewport();view.box.scrollTop=200;fireEvent.scroll(view.box);view.shrink();
 expect(view.box.scrollTop).toBe(200);
});

it("replaces a broken chat thumbnail with a retry that reloads the image", async () => {
  mount();
  fireEvent.error(screen.getByRole("img", { name: "Imagem" }));
  expect(screen.queryByRole("img", { name: "Imagem" })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Tentar carregar imagem novamente" }));
  expect(await screen.findByRole("img", { name: "Imagem" })).toHaveAttribute("src", message.media_url);
});

it("can retry an image whose private URL could not be generated", async () => {
  const retry = vi.fn(async () => undefined);
  const view = render(<MessageList messages={[{ ...message, media_url: null }]} isLoading={false} currentUserId="me" onRetryMedia={retry} />);
  fireEvent.click(screen.getByRole("button", { name: "Tentar carregar imagem novamente" }));
  expect(retry).toHaveBeenCalledOnce();

  view.rerender(<MessageList messages={[message]} isLoading={false} currentUserId="me" onRetryMedia={retry} />);
  expect(await screen.findByRole("img", { name: "Imagem" })).toHaveAttribute("src", message.media_url);
});

it("retries a chat video when loading its preview fails", async () => {
  const retry = vi.fn(async () => undefined);
  const view = render(<MessageList messages={[{ ...message, message_type: "video" }]} isLoading={false} currentUserId="me" onRetryMedia={retry} />);
  fireEvent.error(view.container.querySelector("video")!);
  expect(view.container.querySelector("video")).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Tentar carregar vídeo novamente" }));
  expect(retry).toHaveBeenCalledOnce();
  await screen.findByLabelText("Abrir vídeo do chat");
  expect(view.container.querySelector("video")).toHaveAttribute("src", message.media_url);
});

it("offers an explicit retry when chat audio playback fails", async () => {
  const play = vi.fn().mockRejectedValue(new Error("Offline"));
  const retry = vi.fn(async () => undefined);
  vi.stubGlobal("Audio", class extends EventTarget { play = play; pause() {} });
  render(<MessageList messages={[{ ...message, message_type: "audio" }]} isLoading={false} currentUserId="me" onRetryMedia={retry} />);

  fireEvent.click(screen.getByRole("button", { name: "Reproduzir" }));
  fireEvent.click(await screen.findByRole("button", { name: "Tentar carregar áudio novamente" }));
  expect(retry).toHaveBeenCalledOnce();
  expect(await screen.findByRole("button", { name: "Reproduzir" })).toBeInTheDocument();
});

it("closes the media viewer when the message being viewed is deleted", async () => {
  const view = render(<MessageList messages={[message]} isLoading={false} currentUserId="me" />);
  fireEvent.click(screen.getByRole("button", { name: "Imagem" }));
  expect(await screen.findByRole("dialog", { name: "Visualização de mídia" })).toBeInTheDocument();

  view.rerender(<MessageList messages={[{ ...message, media_url: null, deleted_at: message.created_at }]} isLoading={false} currentUserId="me" />);
  expect(screen.getByText("Mensagem apagada")).toBeInTheDocument();
  expect(screen.queryByRole("dialog", { name: "Visualização de mídia" })).not.toBeInTheDocument();
});

it.each([
  { scrollTop: 200, expected: 200 },
  { scrollTop: 600, expected: 900 },
])("handles incoming messages at scroll position $scrollTop", ({ scrollTop, expected }) => {
  const ref = createRef<HTMLDivElement>();
  const list = (messages: Message[]) => <MessageList ref={ref} messages={messages} isLoading={false} currentUserId="me" />;
  const view = render(list([message]));
  const box = ref.current!;
  let height = 1000;
  let top = scrollTop;
  Object.defineProperties(box, {
    scrollTop: { get: () => top, set: (value: number) => { top = Math.min(value, height - 400); } },
    scrollHeight: { get: () => height },
    clientHeight: { value: 400 },
  });
  fireEvent.scroll(box);

  height = 1300;
  view.rerender(list([message, { ...message, id: "new-text", message_type: "text", media_url: null }]));
  expect(box.scrollTop).toBe(expected);
});
