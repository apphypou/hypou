import AdminMfaGate from "@/components/admin/AdminMfaGate";
import { Navigate, useLocation } from "react-router-dom";
import { useAuth } from "@/hooks/useAuth";
import { Loader2 } from "lucide-react";
import { type AdminRole, useAdminRole } from "@/hooks/useAdminRole";

const AdminProtectedRoute = ({ children, allowedRoles = ["admin", "moderator"] }: { children: React.ReactNode; allowedRoles?: AdminRole[] }) => {
  const { user, loading: authLoading } = useAuth();
  const location = useLocation();
  const { data: roles = [], isLoading: roleLoading, isError: roleError, refetch: refetchRoles } = useAdminRole(user?.id);

  if (authLoading || (roleLoading && !!user)) {
    return (
      <div className="flex items-center justify-center h-screen bg-background">
        <Loader2 className="h-8 w-8 animate-spin text-primary" />
      </div>
    );
  }

  if (!user) {
    const redirect = `${location.pathname}${location.search}`;
    return <Navigate to={`/admin/login?redirect=${encodeURIComponent(redirect)}`} replace />;
  }

  if (roleError) {
    return (
      <div role="alert" className="flex min-h-screen items-center justify-center bg-background p-6 text-center text-foreground">
        <div>
          <h1 className="text-2xl font-bold">Não foi possível verificar seu acesso</h1>
          <p className="mt-2 text-sm text-muted-foreground">Verifique sua conexão e tente novamente.</p>
          <button type="button" onClick={() => void refetchRoles()} className="mt-4 min-h-11 rounded-lg px-4 font-semibold text-primary">Tentar novamente</button>
        </div>
      </div>
    );
  }

  if (!roles.some((role) => allowedRoles.includes(role))) {
    return (
      <div className="flex h-screen items-center justify-center bg-background p-6 text-center text-foreground">
        <div>
          <h1 className="text-2xl font-bold">Acesso restrito</h1>
          <p className="mt-2 text-sm text-muted-foreground">Sua conta não tem permissão para acessar o painel administrativo.</p>
        </div>
      </div>
    );
  }

  return <AdminMfaGate>{children}</AdminMfaGate>;
};

export default AdminProtectedRoute;
