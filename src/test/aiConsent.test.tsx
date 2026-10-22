import {readFileSync} from 'node:fs';
import {it,expect,vi} from 'vitest';
const state=vi.hoisted(()=>({invoke:vi.fn(),from:vi.fn()}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{functions:{invoke:state.invoke},from:state.from}}));
import {moderateItem,validateItemPrice} from '@/services/itemService';
it('requires explicit consent before any upload state or provider request',async()=>{
 await expect(moderateItem('item')).rejects.toThrow(/Autorize/);
 await expect(validateItemPrice('Produto','categoria','used',100)).rejects.toThrow(/Autorize/);
 expect(state.from).not.toHaveBeenCalled();expect(state.invoke).not.toHaveBeenCalled();
});
it('uses the account terms without showing a second consent checkbox in item forms',()=>{
 const createPage=readFileSync('src/pages/NovoItem.tsx','utf8');
 const editPage=readFileSync('src/pages/EditarItem.tsx','utf8');
 for(const page of [createPage,editPage]){
  expect(page).not.toContain('AiDataConsent');
  expect(page).not.toContain('Autorize a análise por IA');
  expect(page).toContain('const aiConsent = true;');
 }
});
