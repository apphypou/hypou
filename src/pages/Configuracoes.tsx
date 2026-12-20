import { passwordUpdateErrorMessage, passwordValidationError } from "@/lib/passwordPolicy";
import { ArrowLeft, CaretRight as ChevronRight, CircleNotch as Loader2, Check, Trash as Trash2 } from "@phosphor-icons/react";
import { App } from "@capacitor/app";
import { Capacitor } from "@capacitor/core";
import { useNavigate } from "react-router-dom";
import ScreenLayout from "@/components/ScreenLayout";
import BottomNav from "@/components/BottomNav";
import { useAuth } from "@/hooks/useAuth";
import { useState, useEffect } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useToast } from "@/hooks/use-toast";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { getBlockedUsers, unblockUser } from "@/services/reportService";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import { getUserCategories, saveUserCategories } from "@/services/profileService";
import { categories as ALL_CATEGORIES } from "@/constants/categories";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { getErrorMessage } from "@/lib/utils";
import { pendingOfferKey, readProposalReminderDisabled, writeProposalReminderDisabled } from "@/lib/proposalReminder";

const proposalReminderKey = ["proposal-reminder-disabled"];

const Configuracoes = () => {
  const navigate = useNavigate();
  const { signOut, deleteAccount, user } = useAuth();
  const { toast } = useToast();
  const queryClient = useQueryClient();
  const [loggingOut, setLoggingOut] = useState(false);
  const [aboutOpen, setAboutOpen] = useState(false);
  const [appVersion, setAppVersion] = useState("");

  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return;
    let active = true;
    App.getInfo().then(({ version, build }) => {
      if (active) setAppVersion(`${version} (${build})`);
    }).catch(() => {});
    return () => { active = false; };
  }, []);

  // Change password state
  const [passwordDialogOpen, setPasswordDialogOpen] = useState(false);
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [changingPassword, setChangingPassword] = useState(false);

  // Delete account state
  const [deleteConfirmOpen, setDeleteConfirmOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);

  // Blocked users state
  const [blockedDialogOpen, setBlockedDialogOpen] = useState(false);
  const [unblockingIds, setUnblockingIds] = useState<string[]>([]);

  // Pending-resume preference (mostra "Você curtiu! Monte sua oferta" ao voltar para o Explorar)
  const reminderQuery = useQuery({
    queryKey: proposalReminderKey,
    queryFn: readProposalReminderDisabled,
    retry: false,
  });
  const disablePendingResume = reminderQuery.data;
  const saveReminder = useMutation({
    mutationFn: writeProposalReminderDisabled,
    onSuccess: async (_, next) => {
      await queryClient.cancelQueries({ queryKey: proposalReminderKey });
      queryClient.setQueryData(proposalReminderKey, next);
      if (next) {
        try { sessionStorage.removeItem(pendingOfferKey); } catch { /* Session storage can be unavailable. */ }
      }
      toast({ title: next ? "Lembrete desativado" : "Lembrete ativado" });
    },
    onError: () => toast({ title: "Não foi possível salvar o lembrete", variant: "destructive" }),
  });
  const togglePendingResume = () => {
    if (disablePendingResume !== undefined && !saveReminder.isPending) saveReminder.mutate(!disablePendingResume);
  };

  // Categories preferences state
  const [categoriesDialogOpen, setCategoriesDialogOpen] = useState(false);
  const [selectedCategoriesDraft, setSelectedCategoriesDraft] = useState<string[] | null>(null);
  const [savingCategories, setSavingCategories] = useState(false);

  useRealtimeInvalidate(
    user
      ? [{ table: "blocked_users", filter: `blocker_id=eq.${user.id}`, invalidateKeys: [["blocked-users", user.id]] }]
      : [],
    !!user
  );

  const blockedQueryKey = ["blocked-users", user?.id];
  const blockedQuery = useQuery({
    queryKey: blockedQueryKey,
    queryFn: () => getBlockedUsers(),
    enabled: !!user && blockedDialogOpen,
    retry: false,
  });
  const { data: blockedUsers = [], refetch: refetchBlocked } = blockedQuery;

  const categoriesQuery = useQuery({
    queryKey: ["user-categories", user?.id],
    enabled: categoriesDialogOpen && !!user,
    staleTime: 0,
    retry: false,
    queryFn: () => getUserCategories(user!.id),
  });
  const categoriesReady = categoriesQuery.isSuccess && !categoriesQuery.isFetching;
  const selectedCategories = selectedCategoriesDraft ?? categoriesQuery.data ?? [];

  const toggleCategory = (label: string) => {
    setSelectedCategoriesDraft((prev) => {
      const selected = prev ?? categoriesQuery.data ?? [];
      return selected.includes(label) ? selected.filter((c) => c !== label) : [...selected, label];
    });
  };

  const handleSaveCategories = async () => {
    if (!user || !categoriesReady || savingCategories) return;
    setSavingCategories(true);
    try {
      await saveUserCategories(user.id, selectedCategories);
      queryClient.invalidateQueries({ queryKey: ["recommended-items"] });
      queryClient.invalidateQueries({ queryKey: ["explore-items"] });
      toast({ title: "Categorias atualizadas! ✨" });
      setCategoriesDialogOpen(false);
    } catch (err: any) {
      toast({ title: "Erro ao salvar categorias", description: getErrorMessage(err), variant: "destructive" });
    } finally {
      setSavingCategories(false);
    }
  };

  const handleLogout = async () => {
    setLoggingOut(true);
    try {
      const scope = await signOut();
      if (scope === "device") {
        toast({
          title: "Você saiu deste aparelho",
          description: "A saída nos outros dispositivos não pôde ser confirmada.",
        });
      }
      navigate("/");
    } catch {
      toast({ title: "Não foi possível sair da conta", description: "Verifique sua conexão e tente novamente.", variant: "destructive" });
    } finally {
      setLoggingOut(false);
    }
  };

  const handleChangePassword = async () => {
    const passwordError = passwordValidationError(newPassword);
    if (passwordError) {
      toast({ title: passwordError, variant: "destructive" });
      return;
    }
    if (newPassword !== confirmPassword) {
      toast({ title: "As senhas não coincidem", variant: "destructive" });
      return;
    }
    setChangingPassword(true);
    try {
      const { error } = await supabase.auth.updateUser({ password: newPassword });
      if (error) throw error;
      toast({ title: "Senha alterada com sucesso! 🔒" });
      setPasswordDialogOpen(false);
      setNewPassword("");
      setConfirmPassword("");
    } catch (error) {
      toast({ title: "Erro ao alterar senha", description: passwordUpdateErrorMessage(error) ?? getErrorMessage(error), variant: "destructive" });
    } finally {
      setChangingPassword(false);
    }
  };

  const handleDeleteAccount = async () => {
    if (!user || deleting) return;
    setDeleting(true);
    try {
      if (!(await deleteAccount())) return;
      queryClient.clear();
      navigate("/excluir-conta?solicitada=1", { replace: true });
    } catch (err: any) {
      toast({ title: "Erro ao excluir conta", description: getErrorMessage(err), variant: "destructive" });
    } finally {
      setDeleting(false);
    }
  };

  const handleUnblock = async (blockedId: string) => {
    if (!user || unblockingIds.includes(blockedId)) return;
    setUnblockingIds((current) => [...current, blockedId]);
    try {
      await unblockUser(user.id, blockedId);
      await queryClient.cancelQueries({ queryKey: blockedQueryKey, exact: true });
      queryClient.setQueryData<Awaited<ReturnType<typeof getBlockedUsers>>>(blockedQueryKey, (current) =>
        current?.filter((blocked) => blocked.user_id !== blockedId));
      void queryClient.invalidateQueries({ queryKey: blockedQueryKey, exact: true });
      void queryClient.invalidateQueries({ queryKey: ["my-favorites", user.id], exact: true });
      toast({ title: "Usuário desbloqueado" });
    } catch {
      toast({ title: "Erro ao desbloquear", variant: "destructive" });
    } finally {
      setUnblockingIds((current) => current.filter((id) => id !== blockedId));
    }
  };

  const groups = [
    { title: "Conta", items: [
      { label: "Alterar senha", onClick: () => setPasswordDialogOpen(true) },
      { label: "Pessoas bloqueadas", onClick: () => setBlockedDialogOpen(true) },
    ] },
    { title: "Preferências", items: [
      { label: "Interesses", onClick: () => { setSelectedCategoriesDraft(null); setCategoriesDialogOpen(true); } },
    ] },
    { title: "Informações", items: [
      { label: "Termos de uso", onClick: () => navigate("/termos") },
      { label: "Política de privacidade", onClick: () => navigate("/privacidade") },
      { label: "Sobre o Hypou", onClick: () => setAboutOpen(true) },
    ] },
  ];

  return (
    <ScreenLayout refreshable={false}>
      <header className="app-header">
        <button type="button" aria-label="Voltar" className="flex h-11 w-11 shrink-0 items-center justify-center rounded-lg focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary" onClick={() => navigate(-1)}>
          <ArrowLeft className="h-5 w-5" aria-hidden />
        </button>
        <h1 className="text-xl font-semibold tracking-tight">Configurações</h1>
      </header>

      <main className="min-h-0 flex-1 w-full px-5 overflow-y-auto pb-[calc(8rem+var(--safe-area-bottom))]">
        {groups.map((group) => (
          <section key={group.title} aria-label={group.title} className="mt-5">
            <h2 className="mb-2 px-4 text-xs font-medium text-foreground/60">{group.title}</h2>
            <div className="overflow-hidden rounded-2xl bg-foreground/[0.04]">
              {group.items.map((item, index) => (
                <button key={item.label} type="button" onClick={item.onClick} className={`flex min-h-14 w-full items-center justify-between gap-3 px-4 py-3 text-left text-[15px] active:bg-foreground/10 focus-visible:outline focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-primary ${index ? "border-t border-foreground/[0.07]" : ""}`}>
                  <span>{item.label}</span>
                  <ChevronRight className="h-4 w-4 shrink-0 text-foreground/40" aria-hidden />
                </button>
              ))}
              {group.title === "Preferências" && (
                <div className="flex items-center justify-between gap-4 border-t border-foreground/[0.07] px-4 py-4">
                  <div>
                    <label htmlFor="proposal-reminder" className="text-[15px]">Lembrete de proposta</label>
                    <p id="proposal-reminder-description" className="mt-1 max-w-64 text-xs leading-relaxed text-foreground/60">Lembrar de montar uma oferta ao voltar ao Explorar.</p>
                    {reminderQuery.isError && (
                      <button type="button" onClick={() => void reminderQuery.refetch()} className="min-h-11 text-xs text-primary underline">
                        Tentar carregar o lembrete novamente
                      </button>
                    )}
                  </div>
                  <button id="proposal-reminder" type="button" role="switch" aria-checked={!disablePendingResume} aria-label="Lembrete de proposta" aria-describedby="proposal-reminder-description" disabled={disablePendingResume === undefined || saveReminder.isPending} onClick={togglePendingResume} className="group flex min-h-11 w-12 shrink-0 items-center rounded-lg focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary disabled:opacity-50">
                    <span className={`flex h-7 w-12 items-center rounded-full p-0.5 transition-colors ${disablePendingResume ? "bg-foreground/25" : "bg-primary"}`}>
                      <span className={`h-6 w-6 rounded-full bg-white shadow-sm transition-transform motion-reduce:transition-none ${disablePendingResume ? "translate-x-0" : "translate-x-5"}`} />
                    </span>
                  </button>
                </div>
              )}
            </div>
          </section>
        ))}
        <button type="button" disabled={loggingOut} onClick={handleLogout} className="mt-6 flex min-h-14 w-full items-center gap-3 rounded-2xl bg-foreground/[0.04] px-4 py-3 text-left text-[15px] disabled:opacity-50">
          {loggingOut && <Loader2 className="h-4 w-4 animate-spin" aria-hidden />}
          {loggingOut ? "Saindo…" : "Sair da conta"}
        </button>
        <button
          type="button"
          onClick={() => setDeleteConfirmOpen(true)}
          disabled={deleting}
          aria-busy={deleting}
          className="mt-3 min-h-11 rounded-lg px-4 py-2 text-sm text-destructive disabled:opacity-60"
        >
          {deleting ? "Solicitando exclusão…" : "Excluir conta"}
        </button>
        <p className="mt-5 px-4 text-xs text-foreground/50">Hypou{appVersion ? ` · ${appVersion}` : ""}</p>
      </main>

      <BottomNav activeTab="perfil" />

      <Dialog open={aboutOpen} onOpenChange={setAboutOpen}>
        <DialogContent className="bg-card border-foreground/10">
          <DialogHeader><DialogTitle>Sobre o Hypou</DialogTitle></DialogHeader>
          <p className="text-sm leading-relaxed text-foreground/70">Encontre itens, descubra interesses em comum e combine trocas com outras pessoas.</p>
          <a href="mailto:hypouapp@gmail.com" className="py-2 text-sm text-primary underline underline-offset-4">hypouapp@gmail.com</a>
          {appVersion && <p className="text-xs text-foreground/50">Versão {appVersion}</p>}
        </DialogContent>
      </Dialog>

      {/* Change Password Dialog */}
      <Dialog open={passwordDialogOpen} onOpenChange={setPasswordDialogOpen}>
        <DialogContent className="bg-card border-foreground/10">
          <DialogHeader>
            <DialogTitle className="text-foreground">Alterar Senha</DialogTitle>
          </DialogHeader>
          <div className="flex flex-col gap-4 mt-2">
            <div>
              <label className="app-label">Nova Senha</label>
              <Input
                type="password"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                disabled={changingPassword}
                placeholder="Mínimo 12 caracteres, com letras e números"
                className="app-field"
              />
            </div>
            <div>
              <label className="app-label">Confirmar Senha</label>
              <Input
                type="password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                disabled={changingPassword}
                placeholder="Repita a senha"
                className="app-field"
              />
            </div>
            <button
              onClick={handleChangePassword}
              disabled={changingPassword}
              className="app-button-primary w-full"
            >
              {changingPassword && <Loader2 className="h-4 w-4 animate-spin" />}
              Salvar Nova Senha
            </button>
          </div>
        </DialogContent>
      </Dialog>

      {/* Blocked Users Dialog */}
      <Dialog open={blockedDialogOpen} onOpenChange={setBlockedDialogOpen}>
        <DialogContent className="bg-card border-foreground/10">
          <DialogHeader>
            <DialogTitle className="text-foreground">Usuários Bloqueados</DialogTitle>
          </DialogHeader>
          <div className="mt-2 space-y-3 max-h-64 overflow-y-auto">
            {blockedQuery.isPending && <p role="status" className="py-8 text-center text-sm text-muted-foreground">Carregando usuários bloqueados...</p>}
            {blockedQuery.isError && (
              <div role="alert" className="text-center text-sm text-muted-foreground">
                <p>Não foi possível carregar os usuários bloqueados.</p>
                <button type="button" onClick={() => void refetchBlocked()} className="min-h-11 px-4 font-semibold text-primary">Tentar novamente</button>
              </div>
            )}
            {blockedQuery.isSuccess && blockedUsers.length === 0 && (
              <p className="text-muted-foreground text-sm text-center py-8">
                Nenhum usuário bloqueado
              </p>
            )}
            {blockedUsers.map((blocked: any) => (
                <div key={blocked.user_id} className="flex items-center gap-3 p-3 rounded-xl bg-background border border-foreground/5">
                  {blocked.avatar_url ? (
                    <img src={blocked.avatar_url} alt="" className="h-10 w-10 rounded-full object-cover" />
                  ) : (
                    <div className="h-10 w-10 rounded-full bg-muted flex items-center justify-center text-sm font-bold text-foreground/30">
                      {(blocked.display_name || "?")[0]?.toUpperCase()}
                    </div>
                  )}
                  <div className="flex-1">
                    <p className="text-sm font-semibold text-foreground">{blocked.display_name || "Usuário"}</p>
                  </div>
                  <button
                    type="button"
                    disabled={unblockingIds.includes(blocked.user_id)}
                    onClick={() => handleUnblock(blocked.user_id)}
                    className="text-xs font-bold text-primary uppercase tracking-wider disabled:opacity-50"
                  >
                    {unblockingIds.includes(blocked.user_id) ? "Desbloqueando…" : "Desbloquear"}
                  </button>
                </div>
              ))}
          </div>
        </DialogContent>
      </Dialog>

      {/* Categories Preferences Dialog */}
      <Dialog open={categoriesDialogOpen} onOpenChange={setCategoriesDialogOpen}>
        <DialogContent className="bg-card border-foreground/10 max-h-[85vh] overflow-hidden flex flex-col">
          <DialogHeader>
            <DialogTitle className="text-foreground">Categorias de Interesse</DialogTitle>
          </DialogHeader>
          <div className="flex items-center justify-between -mt-1">
            <p className="text-xs text-muted-foreground">
              Escolha o que você quer ver no Explorar.
            </p>
            <button
              type="button"
              disabled={!categoriesReady || savingCategories}
              onClick={() =>
                setSelectedCategoriesDraft(
                  selectedCategories.length === ALL_CATEGORIES.length
                    ? []
                    : ALL_CATEGORIES.map((c) => c.label)
                )
              }
              className="text-[11px] font-semibold text-primary hover:text-primary/80 transition-colors px-2.5 py-1 rounded-full border border-primary/30 bg-primary/5 shrink-0"
            >
              {selectedCategories.length === ALL_CATEGORIES.length ? "Limpar todas" : "Selecionar todas"}
            </button>
          </div>
          <div className="grid grid-cols-2 gap-2.5 overflow-y-auto no-scrollbar py-2">
            {ALL_CATEGORIES.map((cat) => {
              const isSelected = selectedCategories.includes(cat.label);
              return (
                <button
                  type="button"
                  aria-pressed={isSelected}
                  disabled={!categoriesReady || savingCategories}
                  key={cat.label}
                  onClick={() => toggleCategory(cat.label)}
                  className={`group relative rounded-2xl bg-background cursor-pointer transition-all active:scale-95 flex items-center gap-2 px-3 py-3 overflow-hidden ${
                    isSelected
                      ? "border border-primary ring-1 ring-primary/50"
                      : "border border-foreground/5"
                  }`}
                >
                  <span className="text-lg shrink-0">{cat.emoji}</span>
                  <span className={`text-xs flex-1 min-w-0 truncate ${isSelected ? "font-semibold text-foreground" : "font-medium text-foreground/60"}`}>
                    {cat.label}
                  </span>
                  {isSelected && (
                    <div className="h-4 w-4 rounded-full bg-primary flex items-center justify-center shrink-0">
                      <Check weight="bold" className="h-2.5 w-2.5 text-primary-foreground" />
                    </div>
                  )}
                </button>
              );
            })}
          </div>
          {categoriesQuery.isFetching && <p role="status" className="text-sm text-muted-foreground">Carregando seus interesses...</p>}
          {categoriesQuery.isError && (
            <p role="alert" className="text-sm text-muted-foreground">
              Não foi possível carregar seus interesses.{" "}
              <button type="button" onClick={() => void categoriesQuery.refetch()} className="inline-flex min-h-11 items-center text-primary underline">Tentar novamente</button>
            </p>
          )}
          <button
            onClick={handleSaveCategories}
            disabled={savingCategories || !categoriesReady}
            className="app-button-primary w-full"
          >
            {savingCategories && <Loader2 className="h-4 w-4 animate-spin" />}
            Salvar Preferências
          </button>
        </DialogContent>
      </Dialog>

      {/* Delete Account Confirmation */}
      <AlertDialog open={deleteConfirmOpen} onOpenChange={setDeleteConfirmOpen}>
        <AlertDialogContent className="bg-card border-foreground/10">
          <AlertDialogHeader>
            <AlertDialogTitle className="flex items-center gap-2 text-foreground">
              <Trash2 className="h-5 w-5 text-destructive" />
              Excluir Conta
            </AlertDialogTitle>
            <AlertDialogDescription className="text-muted-foreground">
              Tem certeza que deseja excluir sua conta permanentemente? Todos os seus itens, trocas e dados serão apagados. Esta ação não pode ser desfeita.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              onClick={handleDeleteAccount}
              disabled={deleting}
              className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
            >
              {deleting ? <Loader2 className="h-4 w-4 animate-spin" /> : "Excluir permanentemente"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </ScreenLayout>
  );
};

export default Configuracoes;
