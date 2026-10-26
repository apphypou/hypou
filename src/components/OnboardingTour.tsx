import { useRef, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import * as Dialog from "@radix-ui/react-dialog";
import OnboardingTourPreview from "./OnboardingTourPreview";
import { getProfile, updateProfile } from "@/services/profileService";
import "./OnboardingTour.css";

const STEPS = [
  { title: "Encontre sua próxima troca", description: "Veja as fotos, confira o valor e toque em Detalhes." },
  { title: "Gostou? Dê like.", description: "Arraste à direita para curtir e à esquerda para passar. Ou toque no coração." },
  { title: "Monte sua proposta", description: "Ofereça itens, dinheiro ou os dois. O chat abre após o aceite." },
];

const OnboardingTour = ({ userId }: { userId: string }) => {
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDivElement>(null);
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

  if (isLoading || isError || !profile?.onboarding_completed || dismissedUser === userId || localStorage.getItem(completionKey) || profile?.product_tour_completed_at) return null;

  const step = STEPS[stepIndex];
  const isLastStep = stepIndex === STEPS.length - 1;

  return (
    <Dialog.Root open onOpenChange={(open) => { if (!open) complete(); }}>
      <Dialog.Portal>
        <Dialog.Overlay className="tour-overlay" />
        <Dialog.Content ref={dialogRef} tabIndex={-1} className="tour-dialog" onOpenAutoFocus={(event) => { event.preventDefault(); dialogRef.current?.focus({ preventScroll: true }); }} onInteractOutside={(event) => event.preventDefault()} data-pull-refresh-disabled="true">
          <header className="tour-header">
            {stepIndex > 0 ? <button type="button" onClick={() => setStepIndex((current) => current - 1)} className="tour-back">Voltar</button> : <span aria-hidden="true" />}
            <div className="tour-progress" role="progressbar" aria-label="Progresso do tutorial" aria-valuemin={1} aria-valuemax={STEPS.length} aria-valuenow={stepIndex + 1} aria-valuetext={`${stepIndex + 1} de ${STEPS.length}`}>
              <span className="tour-progress-track" aria-hidden="true">
                {STEPS.map((_, index) => <span key={index} data-complete={index <= stepIndex} />)}
              </span>
              <span aria-hidden="true">{stepIndex + 1} de {STEPS.length}</span>
            </div>
            <button type="button" onClick={complete} className="tour-skip">Pular</button>
          </header>
          <div className="tour-body">
            <div className="tour-copy" aria-live="polite">
              <Dialog.Title>{step.title}</Dialog.Title>
              <Dialog.Description>{step.description}</Dialog.Description>
            </div>
            <OnboardingTourPreview step={stepIndex} />
          </div>
          <footer className="tour-footer">
            <button type="button" onClick={() => isLastStep ? complete() : setStepIndex((current) => current + 1)} className="tour-primary">
              {isLastStep ? "Começar a explorar" : "Continuar"}
            </button>
          </footer>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
};

export default OnboardingTour;
