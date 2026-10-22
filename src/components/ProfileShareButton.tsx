import { useState } from "react";
import { ShareNetwork } from "@phosphor-icons/react";
import { buildPublicProfileUrl, shareContent } from "@/lib/share";
import { useToast } from "@/hooks/use-toast";

export default function ProfileShareButton({ userId, name, own = false }: { userId: string; name?: string | null; own?: boolean }) {
  const [sharing, setSharing] = useState(false);
  const { toast } = useToast();
  const share = async () => {
    if (sharing) return;
    setSharing(true);
    try {
      await shareContent({ title: `${name || "Perfil"} — HYPOU`, text: own ? "Veja meu perfil e meus itens no HYPOU." : `Veja o perfil de ${name || "esta pessoa"} no HYPOU.`, url: buildPublicProfileUrl(userId) });
    } catch (error) {
      if (!(error instanceof Error && error.name === "AbortError")) toast({ title: "Não foi possível compartilhar o perfil", description: "Tente novamente em instantes.", variant: "destructive" });
    } finally { setSharing(false); }
  };
  return <button type="button" onClick={() => void share()} disabled={sharing} aria-label={own ? "Compartilhar meu perfil" : "Compartilhar perfil"} className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full text-foreground/70 active:bg-foreground/10 disabled:opacity-50"><ShareNetwork size={21} aria-hidden="true" /></button>;
}
