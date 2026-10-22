import { X, Lightning as Zap, ChatTeardropText as MessageSquare, Star, Diamond, ArrowUpRight, Handshake, CircleNotch as Loader2, Money as Banknote } from "@phosphor-icons/react";
import NeonButton from "@/components/NeonButton";
import { useMatch } from "@/hooks/useMatches";
import { useParams, useNavigate } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useMatchRating } from "@/hooks/useRatings";
import RatingDialog from "@/components/RatingDialog";
import { useState, useEffect, useRef } from "react";
import { formatValue } from "@/lib/utils";
import { cdnMedium } from "@/lib/imageUrl";

// Confetti particle component
const Confetti = () => {
  const canvasRef = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    canvas.width = canvas.offsetWidth;
    canvas.height = canvas.offsetHeight;

    const colors = [
      "hsl(184, 85%, 50%)",
      "hsl(184, 85%, 65%)",
      "hsl(184, 60%, 40%)",
      "hsl(50, 100%, 60%)",
      "hsl(320, 80%, 60%)",
      "hsl(40, 95%, 55%)",
      "hsl(160, 70%, 50%)",
    ];

    const particles = Array.from({ length: 80 }, () => ({
      x: Math.random() * canvas.width,
      y: -10 - Math.random() * canvas.height * 0.5,
      w: 4 + Math.random() * 6,
      h: 3 + Math.random() * 4,
      color: colors[Math.floor(Math.random() * colors.length)],
      vx: (Math.random() - 0.5) * 3,
      vy: 1.5 + Math.random() * 3,
      rot: Math.random() * 360,
      rotSpeed: (Math.random() - 0.5) * 8,
      opacity: 1,
    }));

    let raf: number;
    const animate = () => {
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      let alive = false;
      for (const p of particles) {
        p.x += p.vx;
        p.y += p.vy;
        p.vy += 0.04;
        p.rot += p.rotSpeed;
        if (p.y > canvas.height * 0.7) p.opacity -= 0.015;
        if (p.opacity <= 0) continue;
        alive = true;
        ctx.save();
        ctx.translate(p.x, p.y);
        ctx.rotate((p.rot * Math.PI) / 180);
        ctx.globalAlpha = Math.max(0, p.opacity);
        ctx.fillStyle = p.color;
        ctx.fillRect(-p.w / 2, -p.h / 2, p.w, p.h);
        ctx.restore();
      }
      if (alive) raf = requestAnimationFrame(animate);
    };
    raf = requestAnimationFrame(animate);
    return () => cancelAnimationFrame(raf);
  }, []);

  return (
    <canvas
      ref={canvasRef}
      className="absolute inset-0 w-full h-full pointer-events-none z-50"
    />
  );
};

const Match = () => {
  const { matchId } = useParams<{ matchId: string }>();
  const { data: match, isLoading } = useMatch(matchId || null);
  const { user } = useAuth();
  const navigate = useNavigate();
  const [showRating, setShowRating] = useState(false);

  const otherUserId = match
    ? (match.my_item_side === "a" ? match.other_user.user_id : match.other_user.user_id)
    : undefined;

  const { data: existingRating } = useMatchRating(matchId || undefined, user?.id);

  // Get conversation ID for this match
  const { data: convData, isError: conversationError, isFetching: conversationLoading, refetch: retryConversation } = useQuery({
    queryKey: ["match-conversation", matchId],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("conversations")
        .select("id")
        .eq("match_id", matchId!)
        .abortSignal(AbortSignal.timeout(8000)).single();
      if (error) throw error;
      return data;
    },
    enabled: !!matchId,
  });

  // Show celebration only once per match — afterwards skip straight to chat
  useEffect(() => {
    if (!matchId) return;
    const seenKey = `match-celebrated-${matchId}`;
    if (localStorage.getItem(seenKey) && convData?.id) {
      navigate(`/chat/${convData.id}`, { replace: true });
    } else if (match) {
      localStorage.setItem(seenKey, "1");
    }
  }, [matchId, convData?.id, match, navigate]);

  const handleStartChat = () => {
    if (convData?.id) {
      navigate(`/chat/${convData.id}`);
    } else {
      void retryConversation();
    }
  };


  if (isLoading) {
    return (
      <div className="flex h-[100dvh] items-center justify-center bg-background">
        <Loader2 className="h-10 w-10 text-primary animate-spin" />
      </div>
    );
  }

  if (!match) {
    return (
      <div className="flex h-[100dvh] flex-col items-center justify-center bg-background text-center px-6">
        <span className="text-6xl mb-4">🤷</span>
        <h2 className="text-xl font-bold text-foreground mb-2">Match não encontrado</h2>
        <NeonButton variant="ghost" onClick={() => navigate("/partidas")}>Voltar</NeonButton>
      </div>
    );
  }

  const cashOnly = !match.item_a;
  const myItem = cashOnly ? null : match.my_item_side === "a" ? match.item_a : match.item_b;
  const theirItem = cashOnly ? match.item_b : match.my_item_side === "a" ? match.item_b : match.item_a;
  const myImage = myItem?.item_images?.[0]?.image_url;
  const theirImage = theirItem?.item_images?.[0]?.image_url;

  return (
    <div className="relative flex h-[100dvh] w-full flex-col bg-background overflow-hidden">
      {/* Confetti Animation */}
      <Confetti />
      {/* Background gradient */}
      <div className="absolute inset-0 bg-gradient-to-b from-background to-background" />
      <div className="absolute inset-0 bg-gradient-to-b from-primary/10 to-transparent" />

      {/* Floating particles */}
      <div className="absolute inset-0 overflow-hidden pointer-events-none opacity-60">
        <Star weight="fill" className="absolute top-[15%] left-[10%] h-5 w-5 text-primary animate-float" />
        <Diamond className="absolute top-[25%] right-[15%] h-3 w-3 text-primary animate-float-delayed opacity-60" />
        <div className="absolute top-[10%] left-[50%] h-2 w-2 rounded-full bg-primary/40 animate-pulse" />
        <ArrowUpRight className="absolute bottom-[30%] right-[10%] h-3 w-3 text-primary animate-pulse" />
      </div>

      {/* Top Bar */}
      <div className="flex items-center p-6 justify-between relative z-10">
        <button
          onClick={() => navigate("/partidas")}
          className="flex items-center justify-center h-10 w-10 rounded-full bg-foreground/5 backdrop-blur-sm border border-foreground/10 text-foreground hover:bg-foreground/10 transition-colors"
        >
          <X className="h-5 w-5" />
        </button>
        <div className="flex items-center gap-1 opacity-50">
          <Zap weight="fill" className="h-4 w-4 text-primary" />
          <span className="text-primary text-xs font-bold tracking-widest uppercase">Hypou!</span>
        </div>
        <div className="h-10 w-10" />
      </div>

      {/* Main Content */}
      <div className="flex-1 flex flex-col items-center justify-center relative z-10 w-full max-w-md mx-auto px-6">
        {/* Connection Visuals */}
        <div className="relative mb-10 w-full flex justify-center items-center h-48">
          <div className="absolute w-48 h-48 bg-primary/30 rounded-full blur-[60px] top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2" />
          <div className="absolute w-32 h-[2px] bg-gradient-to-r from-transparent via-primary to-transparent opacity-50 top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 z-0" />

          {/* Left Image - My item */}
          <div className="relative z-10 animate-float">
            <div className="w-32 h-32 rounded-full border-4 border-background overflow-hidden shadow-2xl ring-2 ring-primary/50 translate-x-4">
              {myImage ? (
                <img src={cdnMedium(myImage)} alt={myItem?.name || "Item"} className="w-full h-full object-cover" />
              ) : (
                <div className="w-full h-full bg-card flex items-center justify-center text-primary">
                  {cashOnly ? <Banknote className="h-12 w-12" /> : "📦"}
                </div>
              )}
            </div>
          </div>

          {/* Center Match Icon */}
          <div className="absolute z-30 bg-primary text-primary-foreground rounded-full p-2 border-4 border-background shadow-lg neon-glow scale-125">
            <Handshake className="h-6 w-6" />
          </div>

          {/* Right Image - Their item */}
          <div className="relative z-20 animate-float-delayed">
            <div className="w-32 h-32 rounded-full border-4 border-background overflow-hidden shadow-2xl ring-2 ring-primary/50 -translate-x-4">
              {theirImage ? (
                <img src={cdnMedium(theirImage)} alt={theirItem?.name || "Item"} className="w-full h-full object-cover" />
              ) : (
                <div className="w-full h-full bg-card flex items-center justify-center text-2xl">📦</div>
              )}
            </div>
          </div>
        </div>

        {/* Text Content */}
        <div className="text-center space-y-4 mb-8">
          <h1 className="text-5xl font-extrabold tracking-tight leading-tight drop-shadow-lg">
            <span className="bg-gradient-to-r from-[hsl(184,85%,50%)] via-[hsl(184,60%,65%)] to-[hsl(184,85%,42%)] bg-clip-text text-transparent" style={{ filter: "drop-shadow(0 0 20px hsl(184 85% 50% / 0.5))" }}>Hypou!</span>
          </h1>
          <p className="text-foreground/70 text-base font-normal leading-relaxed max-w-xs mx-auto">
            Você e <span className="text-primary font-semibold">{match.other_user.display_name || "alguém"}</span> {cashOnly ? "podem negociar este produto." : "têm interesse em trocar itens."}
          </p>
          {/* Matched Asset Detail */}
          <div className="inline-flex items-center gap-2 px-4 py-2 bg-foreground/5 rounded-full border border-foreground/5 mt-2">
            <span className="text-foreground text-xs font-medium">{cashOnly ? formatValue(match.cash_amount_cents || 0) : myItem?.name}</span>
            <svg className="h-3 w-3 text-primary mx-1" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M7 16l5-5-5-5M17 8l-5 5 5 5" />
            </svg>
            <span className="text-foreground text-xs font-medium">{theirItem?.name}</span>
          </div>
        </div>
      </div>

      {/* Footer Actions */}
      <div className="p-6 pb-8 w-full max-w-md mx-auto relative z-10 flex flex-col gap-4">
        {conversationError && <p role="alert" className="text-sm text-destructive">Não foi possível abrir a conversa. Toque abaixo para tentar novamente.</p>}
        <NeonButton variant="primary" icon={MessageSquare} iconPosition="left" onClick={handleStartChat} disabled={conversationLoading} className="shadow-[0_0_20px_hsl(var(--primary)/0.4)] hover:shadow-[0_0_30px_hsl(var(--primary)/0.6)]">
          Iniciar conversa
        </NeonButton>
        <NeonButton variant="ghost" size="sm" onClick={() => navigate("/explorar")}>
          Ver mais trocas
        </NeonButton>
      </div>

      {/* Rating Dialog */}
      {user && matchId && otherUserId && (
        <RatingDialog
          open={showRating}
          onClose={() => setShowRating(false)}
          matchId={matchId}
          raterId={user.id}
          ratedId={otherUserId}
          ratedName={match.other_user.display_name || "Usuário"}
        />
      )}
    </div>
  );
};

export default Match;
