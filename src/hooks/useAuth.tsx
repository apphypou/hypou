import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { supabase } from "@/integrations/supabase/client";
import type { User, Session } from "@supabase/supabase-js";
import { getAuthRedirectUrl, markOAuthPending } from "@/lib/authRedirect";
import { App as CapacitorApp } from "@capacitor/app";
import { Capacitor } from "@capacitor/core";
import { forgetDevicePushToken, getRememberedDevicePushToken } from "@/lib/devicePushToken";

interface AuthContextType {
  user: User | null;
  session: Session | null;
  loading: boolean;
  accountDeletionRequested: boolean;
  signUp: (email: string, password: string, displayName: string) => Promise<{ error: Error | null; user: User | null; emailAlreadyRegistered: boolean }>;
  signIn: (email: string, password: string) => Promise<{ error: Error | null }>;
  signOut: () => Promise<void>;
  deleteAccount: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<User | null>(null);
  const [session, setSession] = useState<Session | null>(null);
  const [loading, setLoading] = useState(true);
  const [accountDeletionRequested, setAccountDeletionRequested] = useState(false);

  useEffect(() => {
    const { data: { subscription } } = supabase.auth.onAuthStateChange((event, session) => {
      if (event === "SIGNED_IN" && session?.user) setAccountDeletionRequested(false);
      setSession(session);
      setUser(session?.user ?? null);
      setLoading(false);
    });

    let active = true;
    supabase.auth.getSession().then(({ data: { session } }) => {
      if (!active) return;
      setSession(session);
      setUser(session?.user ?? null);
      setLoading(false);
    }).catch(() => { if (active) setLoading(false); });

    return () => { active = false; subscription.unsubscribe(); };
  }, []);

  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return;

    let cancelled = false;
    let listener: { remove: () => Promise<void> } | undefined;
    void CapacitorApp.addListener("appStateChange", async ({ isActive }) => {
      if (!isActive || cancelled) return;
      const { data } = await supabase.auth.getSession();
      if (cancelled) return;
      setSession(data.session);
      setUser(data.session?.user ?? null);
      setLoading(false);
    }).then((handle) => {
      listener = handle;
      if (cancelled) void handle.remove();
    });

    return () => {
      cancelled = true;
      void listener?.remove();
    };
  }, []);

  const signUp = async (email: string, password: string, displayName: string) => {
    if (Capacitor.isNativePlatform()) markOAuthPending();
    const { data, error } = await supabase.auth.signUp({
      email,
      password,
      options: {
        data: { display_name: displayName },
        emailRedirectTo: getAuthRedirectUrl("/onboarding"),
      },
    });
    // With email confirmation enabled Supabase intentionally returns an
    // obfuscated user for an existing email. `identities` is empty in that
    // response, which lets this registration form avoid sending a new OTP.
    const emailAlreadyRegistered = !error && !!data.user && data.user.identities?.length === 0;
    return { error: error as Error | null, user: data?.user ?? null, emailAlreadyRegistered };
  };

  const signIn = async (email: string, password: string) => {
    const { error } = await supabase.auth.signInWithPassword({ email, password });
    return { error: error as Error | null };
  };

  const signOut = async () => {
    const pushToken = getRememberedDevicePushToken();
    if (pushToken) {
      const { error } = await supabase.rpc("unregister_device_token", { p_token: pushToken });
      if (!error) forgetDevicePushToken();
    }
    const { error } = await supabase.auth.signOut();
    if (error) throw error;
    window.dispatchEvent(new Event("hypou:signed-out"));
  };

  const deleteAccount = async () => {
    const appleLinked = user?.identities?.some(identity => identity.provider === "apple");
    const appleCode = appleLinked && Capacitor.isNativePlatform() && Capacitor.getPlatform() === "ios"
      ? await (await import("@/lib/nativeSocialAuth")).authorizeAppleAccountDeletion() : undefined;
    const { data, error } = await supabase.functions.invoke("delete-account", {
      body: appleCode ? { apple_authorization_code: appleCode } : {},
    });
    if (error) throw error;
    if (data?.error) throw new Error(data.error);
    if (data?.success !== true) throw new Error("Não foi possível confirmar a exclusão da conta");
    setAccountDeletionRequested(true);

    try {
      const { error: signOutError } = await supabase.auth.signOut({ scope: "local" });
      if (signOutError) throw signOutError;
    } catch {
      // A failed revocation must not retain a deleted identity on this device.
      // Matches the default storage key for the project in supabase/client.ts.
      const key = `sb-${new URL(import.meta.env.VITE_SUPABASE_URL).hostname.split(".")[0]}-auth-token`;
      localStorage.removeItem(key);
      localStorage.removeItem(`${key}-code-verifier`);
    }
    forgetDevicePushToken();
    setSession(null);
    setUser(null);
    window.dispatchEvent(new Event("hypou:signed-out"));
  };

  return (
    <AuthContext.Provider value={{ user, session, loading, accountDeletionRequested, signUp, signIn, signOut, deleteAccount }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within AuthProvider");
  return context;
};
