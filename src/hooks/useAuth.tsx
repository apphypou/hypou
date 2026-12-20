import { createContext, useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { supabase } from "@/integrations/supabase/client";
import { FunctionsFetchError, isAuthRetryableFetchError, type User, type Session } from "@supabase/supabase-js";
import { getAuthRedirectUrl, markOAuthPending } from "@/lib/authRedirect";
import { App as CapacitorApp } from "@capacitor/app";
import { Capacitor } from "@capacitor/core";
import { forgetDevicePushToken, getRememberedDevicePushToken } from "@/lib/devicePushToken";
import { clearPendingChats } from "@/lib/chatPendingText";
import { authStorage } from "@/lib/authStorage";
import { LOCAL_LOGOUT_SESSION_CHANGED } from "@/lib/supabaseFetch";

interface AuthContextType {
  user: User | null;
  session: Session | null;
  loading: boolean;
  accountDeletionRequested: boolean;
  signUp: (email: string, password: string, displayName: string, termsAccepted?: boolean) => Promise<{ error: Error | null; user: User | null; emailAlreadyRegistered: boolean }>;
  signIn: (email: string, password: string) => Promise<{ error: Error | null }>;
  signOut: () => Promise<"global" | "device">;
  deleteAccount: () => Promise<boolean>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);
const authTokenStorageKey = () => `sb-${new URL(import.meta.env.VITE_SUPABASE_URL).hostname.split(".")[0]}-auth-token`;

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<User | null>(null);
  const [session, setSession] = useState<Session | null>(null);
  const [loading, setLoading] = useState(true);
  const [accountDeletionRequested, setAccountDeletionRequested] = useState(false);
  const sessionRevision = useRef(0);
  const currentUserId = useRef<string | null>(null);

  useEffect(() => {
    const { data: { subscription } } = supabase.auth.onAuthStateChange((event, session) => {
      sessionRevision.current += 1;
      currentUserId.current = session?.user?.id ?? null;
      if (event === "SIGNED_OUT") void clearPendingChats();
      if (event === "SIGNED_IN" && session?.user) setAccountDeletionRequested(false);
      setSession(session);
      setUser(session?.user ?? null);
      setLoading(false);
    });

    let active = true;
    // An auth event can arrive while a session snapshot is still resolving.
    const revision = sessionRevision.current;
    supabase.auth.getSession().then(({ data: { session } }) => {
      if (!active || revision !== sessionRevision.current) return;
      currentUserId.current = session?.user?.id ?? null;
      setSession(session);
      setUser(session?.user ?? null);
      setLoading(false);
    }).catch(() => {
      if (active && revision === sessionRevision.current) setLoading(false);
    });

    return () => { active = false; subscription.unsubscribe(); };
  }, []);

  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return;

    let cancelled = false;
    let listener: { remove: () => Promise<void> } | undefined;
    void CapacitorApp.addListener("appStateChange", async ({ isActive }) => {
      if (!isActive || cancelled) return;
      const revision = sessionRevision.current;
      const { data } = await supabase.auth.getSession();
      if (cancelled || revision !== sessionRevision.current) return;
      currentUserId.current = data.session?.user?.id ?? null;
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

  const signUp = async (email: string, password: string, displayName: string, termsAccepted = false) => {
    if (Capacitor.isNativePlatform()) markOAuthPending();
    const { data, error } = await supabase.auth.signUp({
      email,
      password,
      options: {
        data: { display_name: displayName, terms_accepted: termsAccepted },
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

  const signOut = async (): Promise<"global" | "device"> => {
    const pushToken = getRememberedDevicePushToken();
    if (pushToken) {
      const { error } = await supabase
        .rpc("unregister_device_token", { p_token: pushToken })
        .abortSignal(AbortSignal.timeout(5000));
      // Keep the authenticated session available to retry detaching this device.
      if (error) throw error;
      forgetDevicePushToken();
    }
    const { error } = await supabase.auth.signOut();
    if (error) {
      if (!Capacitor.isNativePlatform() ||
        Capacitor.getPlatform() !== "android" || !isAuthRetryableFetchError(error)) throw error;

      // With the stored token gone, GoTrue can clear the rest of the local
      // session and emit SIGNED_OUT without making a revocation request.
      await authStorage.removeItem(authTokenStorageKey());
      const { error: localError } = await supabase.auth.signOut({ scope: "local" });
      if (localError) throw localError;
    }
    await clearPendingChats();
    window.dispatchEvent(new Event("hypou:signed-out"));
    return error ? "device" : "global";
  };

  const deleteAccount = async () => {
    const ownerId = user?.id;
    if (!ownerId || currentUserId.current !== ownerId) return false;
    const appleLinked = user?.identities?.some(identity => identity.provider === "apple");
    const appleCode = appleLinked && Capacitor.isNativePlatform() && Capacitor.getPlatform() === "ios"
      ? await (await import("@/lib/nativeSocialAuth")).authorizeAppleAccountDeletion() : undefined;
    if (currentUserId.current !== ownerId) return false;
    const { data: { session: authorizedSession }, error: authorizationError } = await supabase.auth.getSession();
    if (currentUserId.current !== ownerId) return false;
    if (authorizationError || !authorizedSession?.access_token) {
      throw new Error("Não foi possível confirmar sua sessão. Tente novamente.");
    }
    if (authorizedSession.user.id !== ownerId) return false;
    // Apple revocation can make two provider requests before enqueueing the deletion.
    const deadline = AbortSignal.timeout(appleCode ? 40_000 : 10_000);
    const { data, error } = await supabase.functions.invoke("delete-account", {
      body: appleCode ? { apple_authorization_code: appleCode } : {},
      headers: { Authorization: `Bearer ${authorizedSession.access_token}` },
      signal: deadline,
    });
    // A late receipt belongs to the account that requested the deletion.
    if (currentUserId.current !== ownerId) return false;
    if (error) {
      if (deadline.aborted || error instanceof FunctionsFetchError) {
        throw new Error("Não foi possível confirmar o pedido de exclusão. Tente novamente.");
      }
      throw error;
    }
    if (data?.error) throw new Error(data.error);
    if (data?.success !== true) throw new Error("Não foi possível confirmar a exclusão da conta");
    setAccountDeletionRequested(true);
    await clearPendingChats();
    if (currentUserId.current !== ownerId) return false;

    const hasDifferentUser = () => currentUserId.current !== null && currentUserId.current !== ownerId;
    try {
      const { error: signOutError } = await supabase.auth.signOut({ scope: "local" });
      if (signOutError?.code === LOCAL_LOGOUT_SESSION_CHANGED) return false;
      if (signOutError) throw signOutError;
    } catch {
      if (hasDifferentUser()) return false;
      // A failed revocation must not retain a deleted identity on this device.
      // Matches the default storage key for the project in supabase/client.ts.
      const key = authTokenStorageKey();
      await Promise.allSettled([
        authStorage.removeItem(key),
        authStorage.removeItem(`${key}-code-verifier`),
        authStorage.removeItem(`${key}-user`),
      ]);
    }
    if (hasDifferentUser()) return false;
    forgetDevicePushToken();
    sessionRevision.current += 1;
    currentUserId.current = null;
    setSession(null);
    setUser(null);
    window.dispatchEvent(new Event("hypou:signed-out"));
    return true;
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
