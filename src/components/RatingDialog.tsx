import { useLayoutEffect, useRef, useState } from "react";
import { Star, CircleNotch as Loader2 } from "@phosphor-icons/react";
import { Content as DialogContent } from "@radix-ui/react-dialog";
import { Dialog, DialogDescription, DialogOverlay, DialogPortal, DialogTitle } from "@/components/ui/dialog";
import { submitRating } from "@/hooks/useRatings";
import { useToast } from "@/hooks/use-toast";
import { useQueryClient } from "@tanstack/react-query";
import { getErrorMessage } from "@/lib/utils";
import { supabase } from "@/integrations/supabase/client";
import { trackProductEventSafely } from "@/services/productAnalyticsService";

interface RatingDialogProps {
  open: boolean;
  onClose: () => void;
  matchId: string;
  raterId: string;
  ratedId: string;
  ratedName: string;
}

async function saveRecommendation(userId: string, score: number, comment: string) {
  const { error } = await supabase.from("nps_responses").insert({
    user_id: userId,
    score,
    comment: comment || null,
  }).abortSignal(AbortSignal.timeout(8000));
  if (!error) trackProductEventSafely("nps_answered", userId, { score });
}

const RatingDialog = (props: RatingDialogProps) => props.open
  ? <RatingForm key={`${props.raterId}:${props.matchId}:${props.ratedId}`} {...props} />
  : null;

const RatingForm = ({ open, onClose, matchId, raterId, ratedId, ratedName }: RatingDialogProps) => {
  const [score, setScore] = useState(0);
  const [hovered, setHovered] = useState(0);
  const [comment, setComment] = useState("");
  const [npsScore, setNpsScore] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);
  const { toast } = useToast();
  const queryClient = useQueryClient();
  const mounted = useRef(false);

  useLayoutEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  const handleSubmit = async () => {
    if (score === 0) {
      toast({ title: "Selecione uma nota", variant: "destructive" });
      return;
    }
    setSaving(true);
    try {
      await submitRating({
        match_id: matchId,
        rater_id: raterId,
        rated_id: ratedId,
        score,
        comment: comment.trim() || undefined,
      });
      queryClient.invalidateQueries({ queryKey: ["match-rating"] });
      queryClient.invalidateQueries({ queryKey: ["user-rating"] });
      queryClient.invalidateQueries({ queryKey: ["user-ratings-list"] });
      queryClient.invalidateQueries({ queryKey: ["profile-stats"] });
      queryClient.invalidateQueries({ queryKey: ["matches"] });
      queryClient.invalidateQueries({ queryKey: ["match", matchId] });
      toast({ title: "Avaliação enviada!" });
      if (mounted.current) onClose();
      if (npsScore !== null) {
        void saveRecommendation(raterId, npsScore, comment.trim()).catch(() => undefined);
      }
    } catch (err: any) {
      if (err.message?.includes("duplicate")) {
        toast({ title: "Você já avaliou esta troca", variant: "destructive" });
      } else {
        toast({ title: "Erro ao avaliar", description: getErrorMessage(err), variant: "destructive" });
      }
    } finally {
      if (mounted.current) setSaving(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={(nextOpen) => { if (!nextOpen) onClose(); }}>
      <DialogPortal>
        <DialogOverlay className="z-[200] bg-background/90 backdrop-blur-md" />
        <DialogContent className="fixed left-1/2 top-1/2 z-[201] max-h-[calc(100dvh-3rem)] w-[calc(100%-3rem)] max-w-sm -translate-x-1/2 -translate-y-1/2 overflow-y-auto overscroll-contain rounded-3xl border border-foreground/10 bg-card p-6" data-pull-refresh-disabled="true">
            <DialogTitle className="text-xl font-extrabold text-foreground text-center mb-1">
              Avaliar Troca
            </DialogTitle>
            <DialogDescription className="text-sm text-muted-foreground text-center mb-6">
              Como foi sua experiência com {ratedName}?
            </DialogDescription>

            {/* Stars */}
            <div className="flex justify-center gap-2 mb-6 max-[359px]:gap-0">
              {[1, 2, 3, 4, 5].map((s) => (
                <button
                  key={s}
                  type="button"
                  aria-label={`${s} ${s === 1 ? "estrela" : "estrelas"}`}
                  aria-pressed={score === s}
                  onMouseEnter={() => setHovered(s)}
                  onMouseLeave={() => setHovered(0)}
                  onClick={() => setScore(s)}
                  className="flex h-11 w-11 shrink-0 items-center justify-center transition-transform active:scale-90"
                >
                  <Star
                    weight={s <= (hovered || score) ? "fill" : "regular"}
                    className={`h-10 w-10 transition-colors ${
                      s <= (hovered || score)
                        ? "text-primary"
                        : "text-muted-foreground"
                    }`}
                  />
                </button>
              ))}
            </div>

            {/* Comment */}
            <textarea
              aria-label="Comentário sobre a troca"
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              placeholder="Comentário (opcional)"
              rows={2}
              maxLength={300}
              className="w-full bg-background border border-foreground/10 text-foreground rounded-xl px-4 py-3 text-sm focus:border-primary focus:ring-1 focus:ring-primary focus:outline-none transition-all placeholder:text-muted-foreground resize-none mb-4"
            />

            <div className="mb-5">
              <p className="text-sm font-semibold text-foreground">De 0 a 10, quanto você indicaria o Hypou?</p>
              <div className="mt-2 grid grid-cols-6 gap-1 max-[399px]:grid-cols-5 max-[359px]:grid-cols-4" role="group" aria-label="Nota de recomendação do Hypou">
                {Array.from({ length: 11 }, (_, value) => <button key={value} type="button" aria-pressed={npsScore === value} onClick={() => setNpsScore(value)} className={`min-h-11 rounded-md text-xs font-bold transition-colors ${npsScore === value ? "bg-primary text-primary-foreground" : "bg-muted text-muted-foreground hover:bg-muted/70"}`}>{value}</button>)}
              </div>
              <div className="mt-1 flex justify-between text-[10px] text-muted-foreground"><span>Não indicaria</span><span>Indicaria muito</span></div>
            </div>

            <div className="flex gap-3">
              <button
                onClick={onClose}
                className="flex-1 h-12 rounded-full border border-foreground/10 text-foreground/60 font-bold text-sm"
              >
                Pular
              </button>
              <button
                onClick={handleSubmit}
                disabled={saving || score === 0}
                className="flex-[2] h-12 rounded-full bg-primary text-primary-foreground font-bold text-sm flex items-center justify-center gap-2 disabled:opacity-50 neon-glow"
              >
                {saving ? <Loader2 className="h-4 w-4 animate-spin" /> : "Enviar"}
              </button>
            </div>
        </DialogContent>
      </DialogPortal>
    </Dialog>
  );
};

export default RatingDialog;
