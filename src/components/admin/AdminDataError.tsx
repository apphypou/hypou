import { Button } from "@/components/ui/button";

export default function AdminDataError({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div role="alert" className="rounded-xl border border-border bg-card p-5 text-sm text-muted-foreground">
      {message}
      <Button type="button" variant="link" onClick={onRetry}>Tentar novamente</Button>
    </div>
  );
}
