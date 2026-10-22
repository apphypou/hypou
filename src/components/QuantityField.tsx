import { useId } from "react";
import { Minus, Plus } from "@phosphor-icons/react";
import { MAX_STOCK } from "@/lib/inventory";

type Props = { label: string; value: number; onChange: (value: number) => void; min?: number; max?: number; description?: string; disabled?: boolean };

export default function QuantityField({ label, value, onChange, min = 1, max = MAX_STOCK, description, disabled }: Props) {
  const id = useId();
  const invalid = !Number.isSafeInteger(value) || value < min || value > max;
  return <div className="min-w-0 space-y-2">
    <label htmlFor={id} className="app-label break-words">{label}</label>
    <div className="flex items-center gap-2">
      <button type="button" aria-label={`Diminuir ${label.toLowerCase()}`} disabled={disabled || invalid || value <= min} onClick={() => onChange(value - 1)} className="flex h-12 w-12 shrink-0 items-center justify-center rounded-xl border border-foreground/15 bg-card text-foreground disabled:opacity-40"><Minus size={18} aria-hidden="true" /></button>
      <input data-vaul-no-drag id={id} type="text" role="spinbutton" inputMode="numeric" pattern="[0-9]*" aria-valuemin={min} aria-valuemax={max} aria-valuenow={Number.isFinite(value) ? value : undefined} onKeyDown={(e) => { if (!invalid && (e.key === "ArrowUp" || e.key === "ArrowDown")) { e.preventDefault(); onChange(Math.max(min, Math.min(max, value + (e.key === "ArrowUp" ? 1 : -1)))); } }} value={Number.isNaN(value) ? "" : value} onChange={(e) => onChange(e.target.value === "" ? NaN : Number(e.target.value))} disabled={disabled} aria-invalid={invalid} aria-describedby={`${id}-hint${invalid ? ` ${id}-error` : ""}`} className="app-field min-w-0 flex-1 text-center text-base tabular-nums" />
      <button type="button" aria-label={`Aumentar ${label.toLowerCase()}`} disabled={disabled || invalid || value >= max} onClick={() => onChange(value + 1)} className="flex h-12 w-12 shrink-0 items-center justify-center rounded-xl border border-foreground/15 bg-card text-foreground disabled:opacity-40"><Plus size={18} aria-hidden="true" /></button>
    </div>
    <p id={`${id}-hint`} className="text-xs leading-relaxed text-muted-foreground">{description || `De ${min} a ${max} unidades.`}</p>
    {invalid && <p id={`${id}-error`} role="alert" className="text-sm text-destructive">Informe uma quantidade inteira entre {min} e {max}.</p>}
  </div>;
}
