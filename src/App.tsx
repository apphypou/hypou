import { useCallback, useEffect, useState } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { Capacitor } from "@capacitor/core";
import { BrowserRouter, useLocation, useNavigate } from "react-router-dom";
import { Toaster } from "@/components/ui/toaster";
import { Toaster as Sonner } from "@/components/ui/sonner";
import { TooltipProvider } from "@/components/ui/tooltip";
import AuthRedirectHandler from "@/components/AuthRedirectHandler";
import AppUpdatePrompt from "@/components/AppUpdatePrompt";
import AndroidBackHandler from "@/components/AndroidBackHandler";
import IncomingCallSheet from "@/components/IncomingCallSheet";
import OfflineScreen from "@/components/OfflineScreen";
import PendingTradeConfirmationDialog from "@/components/PendingTradeConfirmationDialog";
import { AuthProvider } from "@/hooks/useAuth";
import { useAppLifecycleSync } from "@/hooks/useAppLifecycleSync";
import { useGlobalRealtimeAlerts } from "@/hooks/useGlobalRealtimeAlerts";
import { usePushRegistration } from "@/hooks/usePushRegistration";
import { ThemeProvider } from "@/hooks/useTheme";
import { isMarketingRoute } from "@/lib/domainRouting";
import MarketingRoutes from "@/routes/MarketingRoutes";
import ProductRoutes from "@/routes/ProductRoutes";
import { supabase } from "@/integrations/supabase/client";

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      gcTime: 1000 * 60 * 30,
      staleTime: 1000 * 30,
      refetchOnWindowFocus: true,
      refetchOnReconnect: "always",
      refetchOnMount: true,
      retry: 1,
    },
  },
});

if (Capacitor.isNativePlatform()) {
  document.body.classList.add("native-app");
}

function GlobalAlerts() {
  const navigate = useNavigate();
  useGlobalRealtimeAlerts();
  usePushRegistration(navigate);
  useAppLifecycleSync();
  return null;
}

function useOnlineStatus() {
  const [isOnline, setIsOnline] = useState(navigator.onLine);

  const checkConnection = useCallback(() => {
    const online = navigator.onLine;
    setIsOnline(online);
    return online;
  }, []);

  useEffect(() => {
    window.addEventListener("online", checkConnection);
    window.addEventListener("offline", checkConnection);
    return () => {
      window.removeEventListener("online", checkConnection);
      window.removeEventListener("offline", checkConnection);
    };
  }, [checkConnection]);

  return { isOnline, checkConnection };
}

function HostRoutes({ isOnline }: { isOnline: boolean }) {
  const location = useLocation();
  const isMarketing = !Capacitor.isNativePlatform()
    && typeof window !== "undefined"
    && isMarketingRoute(window.location.hostname, location.pathname);

  if (isMarketing) {
    return <MarketingRoutes />;
  }

  return (
    <AuthProvider>
      <AuthRedirectHandler />
      <AndroidBackHandler />
      <GlobalAlerts />
      <AppUpdatePrompt />
      <IncomingCallSheet />
      <PendingTradeConfirmationDialog isOnline={isOnline} />
      <ProductRoutes />
    </AuthProvider>
  );
}

export default function App() {
  const { isOnline, checkConnection } = useOnlineStatus();

  useEffect(() => {
    const clearPrivateCache = () => queryClient.clear();
    let cachedUserId: string | undefined;
    const { data: { subscription } } = supabase.auth.onAuthStateChange((_event, session) => {
      const nextUserId = session?.user.id;
      if (nextUserId !== cachedUserId) clearPrivateCache();
      cachedUserId = nextUserId;
    });
    window.addEventListener("hypou:signed-out", clearPrivateCache);
    return () => {
      subscription.unsubscribe();
      window.removeEventListener("hypou:signed-out", clearPrivateCache);
    };
  }, []);

  return (
    <QueryClientProvider client={queryClient}>
      <ThemeProvider>
        <TooltipProvider>
          <Toaster />
          <Sonner />
          {!isOnline && <OfflineScreen onRetry={checkConnection} />}
          <BrowserRouter>
            <HostRoutes isOnline={isOnline} />
          </BrowserRouter>
        </TooltipProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
}
