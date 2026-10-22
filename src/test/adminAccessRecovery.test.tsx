import {cleanup,fireEvent,screen} from '@testing-library/react';
import {afterEach,expect,it,vi} from 'vitest';
import AdminProtectedRoute from '@/components/admin/AdminProtectedRoute';
import {renderWithProviders} from './helpers/renderWithProviders';
const roles=vi.hoisted(()=>vi.fn());
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:{id:'qa-admin'},loading:false})}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{from:()=>({select:()=>({eq:()=>({in:()=>roles()})})})}}));
vi.mock('@/components/admin/AdminMfaGate',()=>({default:()=> <p>MFA required</p>}));
afterEach(()=>{cleanup();roles.mockReset();});
it('reports role service failure and retries without claiming permission denial or allowing MFA/content',async()=>{
 roles.mockResolvedValueOnce({data:null,error:new Error('QA role read failed')}).mockResolvedValue({data:[{role:'admin'}],error:null});
 renderWithProviders(<AdminProtectedRoute><p>Private panel</p></AdminProtectedRoute>);
 expect(await screen.findByRole('alert')).toBeInTheDocument();expect(screen.queryByText('Private panel')).not.toBeInTheDocument();expect(screen.queryByText('MFA required')).not.toBeInTheDocument();
 fireEvent.click(screen.getByRole('button',{name:'Tentar novamente'}));await screen.findByText('MFA required');
});
it('still denies an account with a successful empty role lookup',async()=>{
 roles.mockResolvedValue({data:[],error:null});renderWithProviders(<AdminProtectedRoute><p>Private panel</p></AdminProtectedRoute>);
 await screen.findByText('Acesso restrito');expect(screen.queryByText('Private panel')).not.toBeInTheDocument();expect(screen.queryByText('MFA required')).not.toBeInTheDocument();
});
