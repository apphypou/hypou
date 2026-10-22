import { useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import * as Dialog from "@radix-ui/react-dialog";
import OnboardingTourPreview from "./OnboardingTourPreview";
import { getProfile, updateProfile } from "@/services/profileService";
import "./OnboardingTour.css";

const STEPS = [
  { title: "Encontre sua próxima troca", description: "Explore os itens e toque em Detalhes para conhecer cada anúncio." },
  { title: "Gostou? Dê like.", description: "Marque o que interessa ou passe para o próximo item." },
  { title: "Monte sua proposta", description: "Escolha o que oferecer e combine os detalhes pelo chat." },
];

const OnboardingTour = ({ userId }: { userId: string }) => {
  const queryClient = useQueryClient();
  const [dismissedUser, setDismissedUser] = useState<string | null>(null);
  const [stepIndex, setStepIndex] = useState(0);
  const completionKey = `hypou:product-tour:${userId}`;
  const { data: profile, isLoading, isError } = useQuery({
    queryKey: ["product-tour", userId],
    queryFn: () => getProfile(userId),
    staleTime: Infinity,
  });

  const complete = () => {
    const completedAt = new Date().toISOString();
    setDismissedUser(userId);
    localStorage.setItem(completionKey, completedAt);
    queryClient.setQueryData(["product-tour", userId], (current: typeof profile) => ({
      ...current,
      product_tour_completed_at: completedAt,
    }));
    void updateProfile(userId, { product_tour_completed_at: completedAt }).catch((error) => {
      console.error("Não foi possível sincronizar a conclusão do tutorial.", error);
    });
  };

  if (isLoading || isError || dismissedUser === userId || localStorage.getItem(completionKey) || profile?.product_tour_completed_at) return null;

  const step = STEPS[stepIndex];
  const isLastStep = stepIndex === STEPS.length - 1;

  return (
    <Dialog.Root open onOpenChange={(open) => { if (!open) complete(); }}>
      <Dialog.Portal>
        <Dialog.Overlay className="tour-overlay" />
        <Dialog.Content className="tour-dialog" onInteractOutside={(event) => event.preventDefault()} data-pull-refresh-disabled="true">
          <div className="mb-2 flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">{stepIndex + 1} de {STEPS.length}</span>
            <button type="button" onClick={complete} className="min-h-11 min-w-11 text-sm text-foreground/70">Pular</button>
          </div>
          <OnboardingTourPreview step={stepIndex} />
          <div className="tour-copy" aria-live="polite">
            <Dialog.Title>{step.title}</Dialog.Title>
            <Dialog.Description>{step.description}</Dialog.Description>
          </div>
          <div className="mt-3 flex items-center gap-3">
            {stepIndex > 0 && <button type="button" onClick={() => setStepIndex((current) => current - 1)} className="min-h-12 px-3 text-sm text-foreground/70">Voltar</button>}
            <button type="button" onClick={() => isLastStep ? complete() : setStepIndex((current) => current + 1)} className="tour-primary">
              {isLastStep ? "Começar a explorar" : "Continuar"}
            </button>
          </div>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
};

export default OnboardingTour;
