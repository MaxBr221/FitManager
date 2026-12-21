import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import type { MembershipRole } from '../auth/types.ts';

interface RoleWorkspacePageProps {
  title: string;
  description: string;
  roleLabel: string;
  roleFilter?: MembershipRole;
}

export function RoleWorkspacePage({
  title,
  description,
  roleLabel,
  roleFilter,
}: RoleWorkspacePageProps) {
  const { user, selectedAcademyId, selectAcademy, logout } = useAuth();
  const navigate = useNavigate();

  const availableMemberships =
    user && roleFilter ? getMembershipsForRole(user, roleFilter) : [];

  const activeAcademyId =
    availableMemberships.find(
      (membership) => membership.academyId === selectedAcademyId,
    )?.academyId ?? availableMemberships[0]?.academyId;

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12 text-slate-900">
      <section className="w-full max-w-lg rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
        <header className="flex items-start justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">
              {title}
            </h1>
            <p className="mt-2 text-sm text-slate-600">{description}</p>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            className="shrink-0 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/30 focus:outline-none"
          >
            Sair
          </button>
        </header>

        {user && (
          <dl className="mt-6 space-y-2 rounded-xl bg-slate-50 p-4 text-sm">
            <div>
              <dt className="font-medium text-slate-500">Usuário</dt>
              <dd className="text-slate-900">{user.name}</dd>
            </div>
            <div>
              <dt className="font-medium text-slate-500">E-mail</dt>
              <dd className="text-slate-900">{user.email}</dd>
            </div>
            <div>
              <dt className="font-medium text-slate-500">Perfil</dt>
              <dd className="text-slate-900">{roleLabel}</dd>
            </div>
          </dl>
        )}

        {availableMemberships.length > 1 && (
          <div className="mt-5">
            <label
              htmlFor="academy-select"
              className="block text-sm font-medium text-slate-700"
            >
              Academia ativa
            </label>
            <select
              id="academy-select"
              value={activeAcademyId ?? ''}
              onChange={(event) => selectAcademy(event.target.value)}
              className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none"
            >
              {availableMemberships.map((membership) => (
                <option key={membership.academyId} value={membership.academyId}>
                  {membership.academyName}
                </option>
              ))}
            </select>
          </div>
        )}

        {availableMemberships.length === 1 && (
          <p className="mt-5 text-sm text-slate-600">
            Academia ativa:{' '}
            <span className="font-medium text-slate-900">
              {availableMemberships[0].academyName}
            </span>
          </p>
        )}
      </section>
    </main>
  );
}
