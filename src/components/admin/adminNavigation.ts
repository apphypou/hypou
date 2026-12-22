import {
  LayoutDashboard,
  BarChart3,
  Users,
  Package,
  Handshake,
  ShieldAlert,
  ListOrdered,
  Activity,
  Bot,
  Rocket,
  FlaskConical,
  Crown,
} from "lucide-react";

export const adminNavigationGroups = [
  { title: "Visão geral", items: [{ title: "Dashboard", url: "/admin", icon: LayoutDashboard }, { title: "Métricas", url: "/admin/metricas", icon: BarChart3 }] },
  { title: "Plataforma", items: [{ title: "Usuários", url: "/admin/usuarios", icon: Users }, { title: "Itens", url: "/admin/itens", icon: Package }, { title: "Trocas", url: "/admin/matches", icon: Handshake }] },
  { title: "Suporte e risco", items: [{ title: "Relatos", url: "/admin/reports", icon: ShieldAlert }, { title: "Status", url: "/admin/status", icon: Activity }] },
  { title: "Crescimento", items: [{ title: "Waitlist", url: "/admin/waitlist", icon: ListOrdered }, { title: "Testadores beta", url: "/admin/testadores-beta", icon: FlaskConical }, { title: "Lançamento", url: "/admin/lancamento", icon: Rocket, adminOnly: true }] },
  { title: "Configurações", items: [{ title: "Membros", url: "/admin/membros", icon: Crown, adminOnly: true }, { title: "Assistente IA", url: "/admin/assistente", icon: Bot }] },
];
