import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

const platformNames: Record<string, string> = { ios: "iOS", android: "Android", web: "Web", unknown: "Sem plataforma" };
function todayInBrazil() {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Sao_Paulo", year: "numeric", month: "2-digit", day: "2-digit",
  }).formatToParts();
  return ["year", "month", "day"].map(name => parts.find(part => part.type === name)?.value).join("-");
}

export default function AdminMobileAcquisition({ days, userId }: { days: number; userId: string }) {
  const cache = useQueryClient();
  const [platform, setPlatform] = useState("ios");
  const [date, setDate] = useState(todayInBrazil);
  const [value, setValue] = useState("");
  const query = useQuery({
    queryKey: ["admin-mobile-acquisition", userId, days],
    queryFn: async ({ signal }) => {
      const { data, error } = await supabase.rpc("admin_mobile_acquisition", { p_days: days }).abortSignal(signal);
      if (error) throw error;
      return data;
    },
    refetchInterval: 30_000,
  });
  const save = useMutation({
    mutationFn: async (count: number) => {
      const { error } = await supabase.from("app_store_downloads").upsert({
        platform, report_date: date, first_time_downloads: count,
      }, { onConflict: "platform,report_date" });
      if (error) throw error;
    },
    onSuccess: () => cache.invalidateQueries({ queryKey: ["admin-mobile-acquisition", userId] }),
  });
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!value.trim() || !date || date > todayInBrazil()) return;
    const count = Number(value);
    if (Number.isInteger(count) && count >= 0 && count <= 2147483647) save.mutate(count);
  }
  const rows = [...(query.data ?? [])].sort((a, b) =>
    Object.keys(platformNames).indexOf(a.platform) - Object.keys(platformNames).indexOf(b.platform));
  return (
    <Card className="brand-card">
      <CardHeader>
        <CardTitle className="text-base">Downloads e acessos por plataforma</CardTitle>
        <p className="text-sm text-muted-foreground">Acessos contam contas únicas com abertura registrada. Cadastros usam a plataforma do primeiro acesso registrado.</p>
      </CardHeader>
      <CardContent className="space-y-5">
        {query.isPending && <p role="status">Carregando dados por plataforma…</p>}
        {query.isError && <p role="alert">Não foi possível carregar os dados por plataforma. <Button variant="link" onClick={() => void query.refetch()}>Tentar novamente</Button></p>}
        {rows.length > 0 && <div className="overflow-x-auto">
          <table className="w-full min-w-[39rem] text-sm">
            <thead><tr className="border-b text-left">
              {["Plataforma", "Contas ativas", "Primeiro acesso com conta", "Cadastros", "Primeiros downloads"].map(label =>
                <th key={label} scope="col" className="px-2 py-3">{label}</th>)}
            </tr></thead>
            <tbody>{rows.map(row => <tr key={row.platform} className="border-b last:border-0">
              <th scope="row" className="px-2 py-3 text-left">{platformNames[row.platform]}</th>
              {[row.active_accounts,row.new_accounts,row.signups].map((count, index) =>
                <td key={index} className="px-2 py-3 tabular-nums">{count.toLocaleString("pt-BR")}</td>)}
              <td className="px-2 py-3 tabular-nums">
                {row.downloads === null ? (row.platform === "ios" || row.platform === "android" ? "Sem dados da loja" : "—") :
                  <>{row.downloads.toLocaleString("pt-BR")} <span className="block text-xs text-muted-foreground">{row.download_days} de {days} dias informados</span></>}
              </td>
            </tr>)}</tbody>
          </table>
        </div>}
        <form onSubmit={submit} className="space-y-3 border-t pt-4">
          <p className="font-medium">Registrar números das lojas</p>
          <p className="text-sm text-muted-foreground">
            Use o total diário de primeiros downloads do <a className="underline" href="https://appstoreconnect.apple.com/">App Store Connect</a> ou de novos usuários do <a className="underline" href="https://play.google.com/console/">Play Console</a>. Salvar novamente atualiza o mesmo dia.
          </p>
          <div className="flex flex-wrap items-end gap-3">
            <div className="space-y-1"><Label htmlFor="store-platform">Plataforma</Label>
              <select className="block h-10 rounded-md border bg-background px-3" id="store-platform" value={platform} onChange={event => setPlatform(event.target.value)}>
                <option value="ios">iOS</option><option value="android">Android</option>
              </select>
            </div>
            <div className="space-y-1"><Label htmlFor="store-date">Dia do relatório</Label>
              <Input id="store-date" required type="date" max={todayInBrazil()} value={date} onChange={event => setDate(event.target.value)} />
            </div>
            <div className="space-y-1"><Label htmlFor="store-count">Quantidade</Label>
              <Input id="store-count" required type="number" min={0} max={2147483647} step={1} value={value} onChange={event => setValue(event.target.value)} />
            </div>
            <Button disabled={save.isPending} type="submit">Salvar total</Button>
          </div>
          {save.isSuccess && <p role="status" className="text-sm">Total salvo.</p>}
          {save.isError && <p role="alert" className="text-sm text-destructive">Não foi possível salvar o total.</p>}
        </form>
      </CardContent>
    </Card>
  );
}
