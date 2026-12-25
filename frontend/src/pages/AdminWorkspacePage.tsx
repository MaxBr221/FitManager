import { useAuth } from '../auth/AuthContext.tsx';
import { Badge } from '../components/ui/Badge.tsx';

/** Tela inicial da Administração da Plataforma (UX-02, ADR-0001). */
export function AdminWorkspacePage() {
  const { user } = useAuth();

  return (
    <section className="mx-auto max-w-4xl space-y-6">
      <header>
        <h1 className="text-2xl font-bold tracking-tight text-ink">
          Administração da Plataforma
        </h1>
        <p className="mt-2 text-sm text-ink-muted">
          Gestão global de academias e biblioteca padrão.
        </p>
      </header>

      {user && (
        <div className="rounded-2xl border border-border-default bg-surface p-6 shadow-sm">
          <dl className="grid gap-4 text-sm sm:grid-cols-3">
            <div className="min-w-0">
              <dt className="font-medium text-ink-subtle">Usuário</dt>
              <dd className="mt-1 break-words font-medium text-ink">{user.name}</dd>
            </div>
            <div className="min-w-0">
              <dt className="font-medium text-ink-subtle">E-mail</dt>
              <dd className="mt-1 break-words text-ink">{user.email}</dd>
            </div>
            <div className="min-w-0">
              <dt className="font-medium text-ink-subtle">Perfil</dt>
              <dd className="mt-1">
                <Badge variant="neutral">Administrador da Plataforma</Badge>
              </dd>
            </div>
          </dl>
        </div>
      )}
    </section>
  );
}
