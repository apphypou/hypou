import { WifiSlash as WifiOff, ArrowClockwise as RefreshCw } from "@phosphor-icons/react";
import * as Dialog from "@radix-ui/react-dialog";
import { useRef, useState } from "react";

const OfflineScreen = ({ onRetry }: { onRetry: () => boolean }) => {
  const [stillOffline, setStillOffline] = useState(false);
  const previousFocus = useRef<HTMLElement | null>(null);
  const retryButton = useRef<HTMLButtonElement>(null);

  return (
    <Dialog.Root open>
      <Dialog.Portal>
        <Dialog.Content
          data-offline-screen
          className="fixed inset-0 z-[9999] flex flex-col items-center justify-center bg-background text-foreground px-8"
          onOpenAutoFocus={(event) => {
            const focused = document.activeElement;
            previousFocus.current = focused instanceof HTMLElement ? focused : null;
            event.preventDefault();
            retryButton.current?.focus({ preventScroll: true });
          }}
          onCloseAutoFocus={(event) => {
            event.preventDefault();
            previousFocus.current?.focus({ preventScroll: true });
          }}
          onEscapeKeyDown={(event) => event.preventDefault()}
          onInteractOutside={(event) => event.preventDefault()}
        >
          <div aria-hidden="true" className="h-20 w-20 rounded-full bg-muted flex items-center justify-center mb-6">
            <WifiOff className="h-10 w-10 text-muted-foreground" />
          </div>
          <Dialog.Title className="text-xl font-bold mb-2">Sem conexão</Dialog.Title>
          <Dialog.Description role="status" className="text-muted-foreground text-sm text-center mb-8 max-w-xs">
            {stillOffline ? "Seu aparelho ainda está sem conexão. Confira o Wi-Fi ou os dados móveis."
              : "Verifique sua internet e tente novamente"}
          </Dialog.Description>
          <button
            ref={retryButton}
            type="button"
            onClick={() => setStillOffline(!onRetry())}
            className="flex items-center gap-2 px-6 py-3 rounded-full bg-primary text-primary-foreground font-bold text-sm uppercase tracking-wider hover:opacity-90 transition-opacity"
          >
            <RefreshCw aria-hidden="true" className="h-4 w-4" />
            Tentar novamente
          </button>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
};

export default OfflineScreen;
