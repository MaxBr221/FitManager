import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import { getDashboardSummary } from '../professional/api.ts';
import type { DashboardSummaryResponse } from '../professional/types.ts';

const QUICK_LINKS = [
  {
    to: ROUTES.professionalStudents,
    title: 'Alunos',
    description: 'Cadastrar, ativar/desativar e abrir análise assistida (IA).',
  },
  {
    to: ROUTES.professionalWorkoutPlans,
    title: 'Fichas',
    description: 'Criar rascunhos, liberar, arquivar ou duplicar fichas.',
  },
  {
    to: ROUTES.professionalExercises,
    title: 'Exercícios',
    description: 'Consultar biblioteca padrão e gerenciar exercícios personalizados.',
  },
  {
    to: ROUTES.professionalAssessments,
    title: 'Avaliações',
    description: 'Registrar peso, altura, % de gordura e notas privadas.',
  },
  {
    to: ROUTES.professionalExerciseRequests,
    title: 'Solicitações',
    description: 'Aprovar ou recusar pedidos enviados pelos alunos.',
  },
] as const;

/** Painel inicial do Profissional conectado a `/api/v1/dashboard/summary` (DSH-01). */
export function ProfessionalWorkspacePage() {
  const { user, accessToken, selectedAcademyId, clearSession } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];
  const activeAcademyId =
    availableMemberships.find((m) => m.academyId === selectedAcademyId)
      ?.academyId ?? availableMemberships[0]?.academyId ?? null;

  const [summary, setSummary] = useState<DashboardSummaryResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);
    setError(null);

    getDashboardSummary({
      accessToken,
      academyId: activeAcademyId,
      signal: controller.signal,
    })
      .then((data) => {
        if (!controller.signal.aborted) {
          setSummary(data);
        }
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted || isAbortError(err)) {
          return;
        }
        if (err instanceof ApiError && err.status === 401) {
          clearSession();
          navigate(ROUTES.login, { replace: true });
          return;
        }
        setError(
          err instanceof ApiError
            ? err.message
            : 'Não foi possível carregar o resumo da academia.',
        );
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, clearSession, navigate, reloadKey]);

  return (
    <section className="mx-auto max-w-5xl space-y-6">
      <header>
        <h1 className="text-2xl font-bold tracking-tight text-ink">
          Área do Profissional
        </h1>
        <p className="mt-1 text-sm text-ink-muted">
          Painel operacional para acompanhar alunos, fichas, exercícios e solicitações.
        </p>
      </header>

      {isLoading ? (
        <LoadingState message="Carregando indicadores..." />
      ) : error ? (
        <ErrorState
          message={error}
          onRetry={() => setReloadKey((k) => k + 1)}
          retryAriaLabel="Tentar carregar indicadores novamente"
        />
      ) : summary ? (
        <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
            <dt className="text-xs font-medium text-ink-subtle">Alunos ativos</dt>
            <dd className="mt-1 text-3xl font-bold text-ink">
              {summary.activeStudentsCount}
            </dd>
          </div>
          <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
            <dt className="text-xs font-medium text-ink-subtle">
              Pendentes de ativação
            </dt>
            <dd className="mt-1 text-3xl font-bold text-ink">
              {summary.pendingActivationCount}
            </dd>
          </div>
          <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
            <dt className="text-xs font-medium text-ink-subtle">Alunos inativos</dt>
            <dd className="mt-1 text-3xl font-bold text-ink">
              {summary.inactiveStudentsCount}
            </dd>
          </div>
          <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
            <dt className="text-xs font-medium text-ink-subtle">
              Fichas para revisar
            </dt>
            <dd className="mt-1 text-3xl font-bold text-brand">
              {summary.plansNeedingReviewCount}
            </dd>
          </div>
        </dl>
      ) : null}

      <section aria-labelledby="quick-access-heading" className="space-y-3">
        <h2
          id="quick-access-heading"
          className="text-sm font-semibold tracking-wide text-ink-muted uppercase"
        >
          Acesso rápido
        </h2>
        <div className="grid gap-4 sm:grid-cols-2">
          {QUICK_LINKS.map((item) => (
            <Link
              key={item.to}
              to={item.to}
              className="group rounded-2xl border border-border-default bg-surface p-5 shadow-sm transition hover:border-brand focus-visible:ring-2 focus-visible:ring-brand focus-visible:outline-none"
            >
              <h3 className="text-base font-semibold text-ink group-hover:text-brand">
                {item.title} →
              </h3>
              <p className="mt-1 text-sm text-ink-muted">{item.description}</p>
            </Link>
          ))}
        </div>
      </section>

      {user && (
        <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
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
