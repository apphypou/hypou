import {user} from './client';
export const useAuth=()=>({user,session:{user},loading:false,signOut:async()=>{},signIn:async()=>({error:null}),signUp:async()=>({error:null}),deleteAccount:async()=>{}});
export const AuthProvider=({children}:any)=>children;
