import {createRef} from 'react';
import {cleanup,fireEvent,render,screen} from '@testing-library/react';
import {afterEach,expect,it} from 'vitest';
import {MessageList} from '@/pages/Conversa/MessageList';
import type{Message}from '@/services/messageService';
afterEach(cleanup);
const message:Message={id:'image',conversation_id:'chat',sender_id:'other',content:'Photo',message_type:'image',media_url:'http://127.0.0.1:55531/photo.png',read_at:null,created_at:'2026-10-22T00:00:00Z'};
function mount(){const ref=createRef<HTMLDivElement>();render(<MessageList ref={ref} messages={[message]} isLoading={false} currentUserId='me'/>);const box=ref.current!;let height=1000;let top=0;Object.defineProperty(box,'scrollTop',{configurable:true,get:()=>top,set:(value:number)=>{top=Math.max(0,Math.min(value,height-400))}});Object.defineProperty(box,'scrollHeight',{configurable:true,get:()=>height});Object.defineProperty(box,'clientHeight',{configurable:true,value:400});return{box,grow:()=>{height=1300}};}
it('keeps the latest content visible when a delayed image grows the list while already at the bottom',()=>{
 const view=mount();view.box.scrollTop=600;fireEvent.scroll(view.box);view.grow();fireEvent.load(screen.getByRole('img',{name:'Imagem'}));expect(view.box.scrollTop+view.box.clientHeight).toBe(view.box.scrollHeight);
});
it('does not pull a reader away from previous messages when media finishes loading',()=>{
 const view=mount();view.box.scrollTop=200;fireEvent.scroll(view.box);view.grow();fireEvent.load(screen.getByRole('img',{name:'Imagem'}));expect(view.box.scrollTop).toBe(200);
});
