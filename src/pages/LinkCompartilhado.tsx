import { useParams } from "react-router-dom";
import { Package, UserCircle } from "lucide-react";
import StoreBadge from "@/components/landing/StoreBadge";
import { APP_STORE_URL, PLAY_STORE_URL } from "@/config/storeLinks";
import { validSharedId } from "@/lib/sharedLinks";

const content = {
  usuario: {
    Icon: UserCircle,
    title: "Conheça este perfil no HYPOU.",
    description: "Abra este perfil no aplicativo HYPOU para ver os itens e os desejos desta pessoa.",
    invalidTitle: "Este link de perfil é inválido.",
    invalidDescription: "Peça para a pessoa compartilhar o perfil novamente pelo aplicativo.",
    action: "Abrir perfil no HYPOU",
  },
  item: {
    Icon: Package,
    title: "Veja este anúncio no HYPOU.",
    description: "Abra o anúncio no aplicativo para ver as fotos e os detalhes da troca.",
    invalidTitle: "Este link de anúncio é inválido.",
    invalidDescription: "Peça para a pessoa compartilhar o anúncio novamente pelo aplicativo.",
    action: "Abrir anúncio no HYPOU",
  },
};

export default function LinkCompartilhado({ resource }: { resource: keyof typeof content }) {
  const { id } = useParams();
  const valid = validSharedId(id);
  const { Icon, title, description, invalidTitle, invalidDescription, action } = content[resource];
  return <main id="conteudo" className="marketing-document marketing-wrap" tabIndex={-1}>
    <Icon size={48} aria-hidden="true" />
    <h1>{valid ? title : invalidTitle}</h1>
    <p className="section-description">{valid ? description : invalidDescription}</p>
    {valid && <a className="marketing-button mt-8" href={`hypou://${resource}/${id}`}>{action}</a>}
    <p className="section-description">Ainda não tem o app?</p>
    <div className="store-links"><StoreBadge store="apple" href={APP_STORE_URL} /><StoreBadge store="google" href={PLAY_STORE_URL} /></div>
  </main>;
}
