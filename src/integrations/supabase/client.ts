// Public configuration is supplied per environment; never use a service-role key.
import { createClient, processLock } from '@supabase/supabase-js';
import { Capacitor } from '@capacitor/core';
import type { Database } from './types';
import { fetchWithSupabaseTimeout, guardAndroidLocalLogout } from '@/lib/supabaseFetch';
import { authStorage } from '@/lib/authStorage';

const SUPABASE_URL = import.meta.env.VITE_SUPABASE_URL;
const SUPABASE_PUBLISHABLE_KEY = import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY;
if (!SUPABASE_URL || !SUPABASE_PUBLISHABLE_KEY) {
  throw new Error("Configure VITE_SUPABASE_URL e VITE_SUPABASE_PUBLISHABLE_KEY para este ambiente.");
}
if (import.meta.env.VITE_APP_ENV === "staging" && new URL(SUPABASE_URL).hostname === "gfvqympaaglkplzbocbl.supabase.co") {
  throw new Error("Homologação não pode usar o banco de produção.");
}

// Import the supabase client like this:
// import { supabase } from "@/integrations/supabase/client";

const storageKey = `sb-${new URL(SUPABASE_URL).hostname.split(".")[0]}-auth-token`;
const android = Capacitor.isNativePlatform() && Capacitor.getPlatform() === "android";

export const supabase = createClient<Database>(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY, {
  global: { fetch: android ? guardAndroidLocalLogout(() => authStorage.getItem(storageKey)) : fetchWithSupabaseTimeout },
  auth: {
    // The native app has one WebView; retain serialization without browser IPC locks.
    ...(Capacitor.isNativePlatform() ? { lock: processLock } : {}),
    storage: authStorage,
    persistSession: true,
    autoRefreshToken: true,
    flowType: "pkce",
  }
});
