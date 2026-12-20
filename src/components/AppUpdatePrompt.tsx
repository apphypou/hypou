import { useEffect, useRef, useState } from "react";
import { Capacitor } from "@capacitor/core";
import { AlertDialog, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter, AlertDialogHeader, AlertDialogTitle } from "@/components/ui/alert-dialog";
import { Button } from "@/components/ui/button";
import { checkForStoreUpdate, openUpdateStore, type StoreUpdate } from "@/services/storeUpdateService";

const RECHECK_INTERVAL_MS = 5 * 60_000;

/** One optional notice per version per app session, including before login. */
export default function AppUpdatePrompt() {
  const [update, setUpdate] = useState<StoreUpdate | null>(null);
  const [opening, setOpening] = useState(false);
  const [error, setError] = useState("");
  const dismissed = useRef(new Set<string>());
  const dismiss = () => {
    if (update) dismissed.current.add(update.key);
    setUpdate(null);
    setError("");
  };

  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return;
    let active = true, inFlight = false, lastCheck = -Infinity;
    const check = async () => {
      if (!active || inFlight || !navigator.onLine || Date.now() - lastCheck < RECHECK_INTERVAL_MS) return;
      inFlight = true;
      lastCheck = Date.now();
      try {
        const next = await checkForStoreUpdate();
        if (active && next !== undefined) setUpdate(next && !dismissed.current.has(next.key) ? next : null);
      } finally { inFlight = false; }
    };
    const recheck = () => { void check(); };
    recheck();
    window.addEventListener("hypou:app-resumed", recheck);
    window.addEventListener("online", recheck);
    return () => {
      active = false;
      window.removeEventListener("hypou:app-resumed", recheck);
      window.removeEventListener("online", recheck);
    };
  }, []);

  const openStore = async () => {
    setOpening(true);
    setError("");
    try { await openUpdateStore(); dismiss(); }
    catch { setError("Não foi possível abrir a loja. Tente novamente."); }
    finally { setOpening(false); }
  };

  return <AlertDialog open={!!update} onOpenChange={open => { if (!open) dismiss(); }}>
    <AlertDialogContent>
      <AlertDialogHeader>
        <AlertDialogTitle>Atualização disponível</AlertDialogTitle>
        <AlertDialogDescription>
          Uma nova versão do Hypou está disponível na {update?.store}. Atualize para receber as melhorias mais recentes.
        </AlertDialogDescription>
      </AlertDialogHeader>
      {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
      <AlertDialogFooter>
        <AlertDialogCancel>Agora não</AlertDialogCancel>
        <Button onClick={() => void openStore()} disabled={opening}>{opening ? "Abrindo loja…" : "Atualizar"}</Button>
      </AlertDialogFooter>
    </AlertDialogContent>
  </AlertDialog>;
}
