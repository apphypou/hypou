import { useEffect, useState } from "react";
import type { CSSProperties, FormEvent } from "react";
import { Link, Outlet, useNavigate } from "react-router-dom";
import { SidebarProvider, SidebarTrigger } from "@/components/ui/sidebar";
import { AdminSidebar } from "@/components/admin/AdminSidebar";
import { adminNavigationGroups } from "@/components/admin/adminNavigation";
import { useAuth } from "@/hooks/useAuth";
import { useAdminRole } from "@/hooks/useAdminRole";
import { useProfile } from "@/hooks/useProfile";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle, DialogTrigger } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Bell, Command, Search } from "lucide-react";

const normalize = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").toLocaleLowerCase("pt-BR");

const AdminLayout = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const { profile } = useProfile();
  const { data: roles = [] } = useAdminRole(user?.id);
  const [search, setSearch] = useState("");
  const [searchOpen, setSearchOpen] = useState(false);
  const isAdmin = roles.includes("admin");
  const term = normalize(search.trim());
  const results = adminNavigationGroups.flatMap(({ items }) => items).filter((item) =>
    (!item.adminOnly || isAdmin) && normalize(item.title).includes(term)
  );

  const changeSearchOpen = (open: boolean) => {
    setSearchOpen(open);
    if (!open) setSearch("");
  };

  const submitSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!term || !results[0]) return;
    changeSearchOpen(false);
    navigate(results[0].url);
  };

  useEffect(() => {
    const openSearch = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setSearchOpen(true);
      }
    };
    window.addEventListener("keydown", openSearch);
    return () => window.removeEventListener("keydown", openSearch);
  }, []);

  return (
    <SidebarProvider style={{ "--sidebar-width": "12.875rem", "--sidebar-width-icon": "3.5rem" } as CSSProperties}>
      <div className="admin-shell min-h-screen flex w-full">
        <AdminSidebar />
        <div className="flex-1 flex flex-col min-w-0 bg-background">
          <header className="admin-topbar sticky top-0 z-10">
            <div className="admin-topbar__left">
              <SidebarTrigger aria-label="Menu do painel" className="admin-topbar__menu" />
            </div>
            <div className="admin-topbar__right">
              <Dialog open={searchOpen} onOpenChange={changeSearchOpen}>
                <DialogTrigger asChild>
                  <button type="button" aria-label="Buscar no painel" className="admin-export-button min-h-10 gap-2 px-3">
                    <Search className="h-4 w-4" />
                    <span className="hidden sm:inline">Buscar no painel</span>
                    <kbd className="hidden items-center gap-0.5 text-muted-foreground md:flex"><Command className="h-3 w-3" />K</kbd>
                  </button>
                </DialogTrigger>
                <DialogContent className="max-w-md">
                  <DialogHeader>
                    <DialogTitle>Buscar no painel</DialogTitle>
                    <DialogDescription>Digite o nome de uma página para abrir.</DialogDescription>
                  </DialogHeader>
                  <form onSubmit={submitSearch}>
                    <Input aria-label="Buscar páginas do painel" placeholder="Usuários, itens, trocas…" value={search} onChange={(event) => setSearch(event.target.value)} />
                  </form>
                  {results.length > 0 ? (
                    <nav aria-label="Resultados da busca" className="grid max-h-[45dvh] gap-1 overflow-y-auto">
                      {results.map(({ title, url, icon: Icon }) => (
                        <Link key={url} to={url} onClick={() => changeSearchOpen(false)} className="flex min-h-11 items-center gap-3 rounded-md px-3 text-sm hover:bg-muted focus-visible:outline focus-visible:outline-2 focus-visible:outline-ring">
                          <Icon aria-hidden="true" className="h-4 w-4 text-primary" />
                          {title}
                        </Link>
                      ))}
                    </nav>
                  ) : <p role="status" className="px-2 text-sm text-muted-foreground">Nenhuma página encontrada.</p>}
                </DialogContent>
              </Dialog>
              <Link to="/admin/reports?status=pending" className="admin-icon-button shrink-0" aria-label="Relatos pendentes" title="Relatos pendentes"><Bell className="h-4 w-4" /></Link>
              <div className="flex items-center gap-2.5 pl-1">
                <Avatar className="h-8 w-8">
                  <AvatarImage src={profile?.avatar_url || ""} />
                  <AvatarFallback className="text-xs bg-primary/10 text-primary font-semibold">
                    {(profile?.display_name || user?.email || "A")[0].toUpperCase()}
                  </AvatarFallback>
                </Avatar>
                <span className="text-xs font-medium text-foreground hidden lg:block max-w-[104px] truncate">
                  {profile?.display_name || user?.email || "Equipe Hypou"}
                </span>
              </div>
            </div>
          </header>
          <main className="admin-content flex-1 overflow-auto p-4 md:p-6 xl:p-7">
            <div className="mx-auto max-w-[1536px]">
              <Outlet />
            </div>
          </main>
        </div>
      </div>
    </SidebarProvider>
  );
};

export default AdminLayout;
