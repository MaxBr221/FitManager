import { useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../../auth/authorization.ts';
import { listExerciseRequests } from '../../professional/api.ts';
import { BrandLogo } from '../BrandLogo.tsx';
import { Badge } from '../ui/Badge.tsx';
import { Button } from '../ui/Button.tsx';
import { SkipLink } from '../ui/SkipLink.tsx';

const PROFESSIONAL_SECTIONS = [
  { label: 'Painel', to: ROUTES.professional, end: true },
  { label: 'Alunos', to: ROUTES.professionalStudents, end: false },
  { label: 'Fichas', to: ROUTES.professionalWorkoutPlans, end: false },
  { label: 'Exercícios', to: ROUTES.professionalExercises, end: false },
  { label: 'Avaliações', to: ROUTES.professionalAssessments, end: false },
  { label: 'Solicitações', to: ROUTES.professionalExerciseRequests, end: false },
] as const;

/**
 * Layout operacional da Área do Profissional (UX-02).
 * Inclui navegação lateral com destaque emerald e seletor multi-academia.
 */
export function ProfessionalLayout() {
  const { user, accessToken, selectedAcademyId, selectAcademy, logout } = useAuth();
  const navigate = useNavigate();
  const [pendingRequestsCount, setPendingRequestsCount] = useState(0);

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];

  const activeAcademyId =
    availableMemberships.find(
      (membership) => membership.academyId === selectedAcademyId,
    )?.academyId ?? availableMemberships[0]?.academyId;

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setPendingRequestsCount(0);
      return;
    }
    const controller = new AbortController();
    listExerciseRequests(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      'PENDING',
    )
      .then((items) => {
        if (!controller.signal.aborted && Array.isArray(items)) {
          setPendingRequestsCount(items.length);
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setPendingRequestsCount(0);
        }
      });
    return () => controller.abort();
  }, [accessToken, activeAcademyId]);

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  return (
    <div
      data-layout="professional"
      className="flex min-h-screen flex-col overflow-x-clip bg-canvas text-ink"
    >
      <SkipLink />
      <header className="border-b border-border-default bg-surface">
        <div className="mx-auto flex max-w-7xl flex-col gap-3 px-4 py-3 sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <div className="flex min-w-0 items-center justify-between gap-3 sm:justify-start">
            <BrandLogo size="sm" showWordmark />
            <Badge variant="brand">Profissional</Badge>
          </div>

          <div className="flex min-w-0 flex-wrap items-center gap-3">
            {availableMemberships.length > 1 && (
              <div className="flex w-full min-w-0 flex-col gap-1 sm:w-auto sm:flex-row sm:items-center sm:gap-2">
                <label
                  htmlFor="academy-select"
                  className="shrink-0 text-xs font-medium text-ink-muted sm:text-sm"
                >
                  Academia ativa
                </label>
                <select
                  id="academy-select"
                  value={activeAcademyId ?? ''}
                  onChange={(event) => selectAcademy(event.target.value)}
                  className="min-h-11 w-full min-w-0 max-w-full rounded-lg border border-border-strong bg-surface px-3 py-1.5 text-base text-ink focus:border-brand focus-visible:ring-2 focus-visible:ring-brand focus-visible:ring-offset-1 focus-visible:outline-none sm:min-h-9 sm:w-auto sm:max-w-64 sm:text-sm"
                >
                  {availableMemberships.map((membership) => (
                    <option
                      key={membership.academyId}
                      value={membership.academyId}
                    >
                      {membership.academyName}
                    </option>
                  ))}
                </select>
              </div>
            )}

            {availableMemberships.length === 1 && (
              <span className="truncate text-sm font-medium text-ink-muted">
                {availableMemberships[0].academyName}
              </span>
            )}

            <Button
              variant="secondary"
              size="sm"
              onClick={handleLogout}
              className="shrink-0"
            >
              Sair
            </Button>
          </div>
        </div>
      </header>

      <div className="mx-auto flex w-full max-w-7xl flex-1 flex-col md:flex-row">
        <aside
          aria-label="Seções do profissional"
          className="border-b border-border-default bg-surface px-4 py-3 md:w-60 md:shrink-0 md:border-r md:border-b-0 md:p-5"
        >
          <ul className="flex gap-2 overflow-x-auto md:flex-col md:gap-1">
            {PROFESSIONAL_SECTIONS.map((item) => (
              <li key={item.to} className="shrink-0">
                <NavLink
                  to={item.to}
                  end={item.end}
                  className={({ isActive }) =>
                    `flex min-h-10 items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm transition focus-visible:ring-2 focus-visible:ring-brand focus-visible:outline-none ${
                      isActive
                        ? 'border border-brand-soft-border bg-brand-soft font-semibold text-brand-hover'
                        : 'font-medium text-ink-muted hover:bg-canvas hover:text-ink'
                    }`
                  }
                >
                  <span>{item.label}</span>
                  {item.to === ROUTES.professionalExerciseRequests &&
                    pendingRequestsCount > 0 && (
                      <Badge variant="warning">{pendingRequestsCount}</Badge>
                    )}
                </NavLink>
              </li>
            ))}
          </ul>
        </aside>

        <main
          id="main-content"
          tabIndex={-1}
          className="min-w-0 flex-1 px-4 py-6 sm:px-6 md:p-8"
        >
          <Outlet />
        </main>
      </div>
    </div>
  );
}
