import { ArrowLeft } from "@phosphor-icons/react";
import { useIsPresent } from "framer-motion";
import { useNavigate } from "react-router-dom";
import IconButton from "@/components/IconButton";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";

export default function ItemFormBack({ hasChanges, busy }: { hasChanges: boolean; busy: boolean }) {
  const navigate = useNavigate();
  const isPresent = useIsPresent();

  return (
    <AlertDialog>
      <AlertDialogTrigger asChild>
        <IconButton
          icon={ArrowLeft}
          size="sm"
          aria-label="Voltar"
          data-native-back={isPresent ? "" : undefined}
          disabled={busy || !isPresent}
          onClick={event => {
            if (hasChanges) return;
            event.preventDefault();
            navigate(-1);
          }}
        />
      </AlertDialogTrigger>
      <AlertDialogContent className="bg-card border-foreground/10">
        <AlertDialogHeader>
          <AlertDialogTitle>Descartar alterações?</AlertDialogTitle>
          <AlertDialogDescription>Os dados que você ainda não salvou serão perdidos.</AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogAction
            className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
            onClick={() => navigate(-1)}
          >
            Descartar
          </AlertDialogAction>
          <AlertDialogCancel>Continuar editando</AlertDialogCancel>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
