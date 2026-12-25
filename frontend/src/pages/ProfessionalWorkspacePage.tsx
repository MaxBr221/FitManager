import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole } from '../auth/authorization.ts';

/** Tela inicial do painel do Profissional (UX-02). */
export function ProfessionalWorkspacePage() {
  const { user } = useAuth();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];

  return (
    <section className="mx-auto max-w-4xl space-y-6">
      <header>
        <h1 className="text-2xl font-bold tracking-tight text-ink">
          Área do Profissional
        </h1>
        <p className="mt-2 text-sm text-ink-muted">
          Painel operacional para acompanhar alunos, fichas e treinos.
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
              <dt className="font-medium text-ink-subtle">Academias vinculadas</dt>
              <dd className="mt-1 font-medium text-ink">
                {availableMemberships.length}
              </dd>
            </div>
          </dl>
        </div>
      )}
    </section>
  );
}
