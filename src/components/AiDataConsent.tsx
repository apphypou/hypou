export default function AiDataConsent({ checked, onChange }: { checked: boolean; onChange: (value: boolean) => void }) {
  return <label className="my-5 flex items-start gap-3 rounded-xl border border-border p-4 text-sm text-muted-foreground">
    <input type="checkbox" className="mt-1 h-5 w-5 shrink-0 accent-primary" checked={checked}
      onChange={event => onChange(event.target.checked)} />
    <span>Autorizo o envio do título, descrição, categoria, condição, preço, fotos e miniatura do vídeo
      deste anúncio a serviços de IA de terceiros para moderação e avaliação de preço. O vídeo em si
      não é enviado para análise por IA. A pesquisa de preços pode enviar o nome do produto a serviços
      de pesquisa de mercado. Não inclua dados pessoais no anúncio.
      Sem esta autorização, a análise automática e a publicação não serão realizadas.
      Você pode desmarcar antes de enviar. <a className="underline" href="/privacidade">Política de Privacidade</a></span>
  </label>;
}
