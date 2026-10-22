import { useParams } from "react-router-dom";
import { UserCircle } from "lucide-react";
import StoreBadge from "@/components/landing/StoreBadge";
import { APP_STORE_URL, PLAY_STORE_URL } from "@/config/storeLinks";
import { validProfileId } from "@/lib/profileLinks";

export default function PerfilCompartilhado() {
  const { userId } = useParams();
  const valid = validProfileId(userId);
  return <main id="conteudo" className="marketing-document marketing-wrap" tabIndex={-1}>
    <UserCircle size={48} aria-hidden="true" />
    <h1>{valid ? "Conheça este perfil no HYPOU." : "Este link de perfil é inválido."}</h1>
    <p className="section-description">{valid ? "Abra este perfil no aplicativo HYPOU para ver os itens e os desejos desta pessoa." : "Peça para a pessoa compartilhar o perfil novamente pelo aplicativo."}</p>
    {valid && <a className="marketing-button mt-8" href={`hypou://usuario/${userId}`}>Abrir perfil no HYPOU</a>}
    <p className="section-description">Ainda não tem o app?</p>
    <div className="store-links"><StoreBadge store="apple" href={APP_STORE_URL} /><StoreBadge store="google" href={PLAY_STORE_URL} /></div>
  </main>;
}
