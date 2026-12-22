import { cleanup,fireEvent,screen,waitFor } from '@testing-library/react';
import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import {Route,Routes} from 'react-router-dom';
import AdminLogin from '@/pages/admin/AdminLogin';
import {renderWithProviders} from './helpers/renderWithProviders';
const state=vi.hoisted(()=>({signIn:vi.fn(),signOut:vi.fn(),getUser:vi.fn(),role:vi.fn()}));
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({signIn:state.signIn,signOut:state.signOut})}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{auth:{getUser:()=>state.getUser()},from:()=>({select:()=>({eq:()=>({eq:()=>({maybeSingle:()=>state.role()})})})})}}));
beforeEach(()=>{vi.resetAllMocks();state.signIn.mockResolvedValue({error:null});state.signOut.mockResolvedValue(undefined);state.getUser.mockResolvedValue({data:{user:{id:'qa-admin'}},error:null});state.role.mockResolvedValue({data:{role:'admin'},error:null});});afterEach(cleanup);
function mount(){renderWithProviders(<Routes><Route path='/admin/login' element={<AdminLogin/>}/><Route path='/admin' element={<p>Panel reached</p>}/></Routes>,{route:'/admin/login'});fireEvent.change(screen.getByLabelText('E-mail administrativo'),{target:{value:'qa@hypou.local'}});fireEvent.change(screen.getByLabelText('Senha'),{target:{value:'fake-password'}});}
const submit=()=>fireEvent.click(screen.getByRole('button',{name:'Entrar no painel'}));
it.each(['signIn','getUser','role'] as const)('recovers from a rejected %s promise and accepts a subsequent retry',async(step)=>{
 state[step].mockRejectedValueOnce(new Error('QA network unavailable'));mount();submit();
 expect(await screen.findByRole('alert')).toBeInTheDocument();expect(screen.getByRole('button',{name:'Entrar no painel'})).toBeEnabled();expect(screen.queryByText('Panel reached')).not.toBeInTheDocument();
 submit();await screen.findByText('Panel reached');
});
it('keeps retries available if signing out a non-admin account fails',async()=>{
 state.role.mockResolvedValue({data:null,error:null});state.signOut.mockRejectedValueOnce(new Error('QA logout unavailable'));mount();submit();
 expect(await screen.findByRole('alert')).toBeInTheDocument();expect(screen.getByRole('button',{name:'Entrar no painel'})).toBeEnabled();expect(screen.queryByText('Panel reached')).not.toBeInTheDocument();
});
it('does not misclassify a role read error as an unauthorized account or sign it out',async()=>{
 state.role.mockResolvedValue({data:null,error:new Error('QA role lookup unavailable')});mount();submit();
 expect(await screen.findByRole('alert')).not.toHaveTextContent('Este login é reservado');expect(state.signOut).not.toHaveBeenCalled();expect(screen.getByRole('button',{name:'Entrar no painel'})).toBeEnabled();
});
it('does not sign out an account when identity verification itself fails',async()=>{
 state.getUser.mockResolvedValue({data:{user:null},error:new Error('QA identity unavailable')});mount();submit();
 expect(await screen.findByRole('alert')).toBeInTheDocument();expect(state.signOut).not.toHaveBeenCalled();expect(screen.queryByText('Panel reached')).not.toBeInTheDocument();
});

it('shows a password recovery link without rendering the Hypou logo', () => {
  mount();
  expect(screen.getByRole('link', { name: 'Esqueci minha senha' })).toHaveAttribute('href', '/admin/recuperar-senha');
  expect(screen.queryByRole('img', { name: 'Hypou' })).not.toBeInTheDocument();
});
