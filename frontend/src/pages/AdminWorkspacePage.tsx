import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchAdminOverview } from '../admin/api.ts';
import {
  AUDIT_ACTION_LABELS,
  AUDIT_ORIGIN_LABELS,
  AUDIT_TARGET_LABELS,
  formatAdminDateTime,
  shortenId,
} from '../admin/format.ts';
import type { AdminOverviewData } from '../admin/types.ts';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { ROUTES } from '../auth/authorization.ts';
import { Badge } from '../components/ui/Badge.tsx';
import { buttonClasses } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';

/** Tela inicial da Administração da Plataforma (SAAS-04, UX-02, ADR-0001). */
export function AdminWorkspacePage() {
  const { user, accessToken, clearSession } = useAuth();
  const [overview, setOverview] = useState<AdminOverviewData | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [unexpectedError, setUnexpectedError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const handleRetry = useCallback(() => {
    setReloadKey((prev) => prev + 1);
  }, []);

  useEffect(() => {
    if (!accessToken) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);
    setUnexpectedError(null);

    fetchAdminOverview({ accessToken, signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) {
          setOverview(data);
        }
      })
      .catch((error: unknown) => {
        if (isAbortError(error)) {
          return;
        }
        if (error instanceof ApiError && error.status === 401) {
          clearSession();
          return;
        }
        if (!controller.signal.aborted) {
          setUnexpectedError(
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar os indicadores globais.',
          );
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, clearSession, reloadKey]);

  const academiesActive =
    overview?.academies.status === 'ok'
      ? overview.academies.data.filter((item) => item.active).length
      : null;
  const academiesTotal =
    overview?.academies.status === 'ok' ? overview.academies.data.length : null;

  const exercisesActive =
    overview?.exercises.status === 'ok'
      ? overview.exercises.data.filter((item) => item.active).length
      : null;
  const exercisesTotal =
    overview?.exercises.status === 'ok' ? overview.exercises.data.length : null;

  const usersTotal =
    overview?.users.status === 'ok'
      ? overview.users.data.totalElements
      : null;

  const auditTotal =
    overview?.auditEvents.status === 'ok'
      ? overview.auditEvents.data.totalElements
      : null;

  return (
    <section className="mx-auto max-w-5xl space-y-6">
      <header className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">
            Administração da Plataforma
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Gestão global de academias, biblioteca padrão, contas e trilha de auditoria.
          </p>
        </div>
        <p className="text-xs text-ink-subtle">
          Escopo global sem acesso a dados privados de alunos, fichas ou avaliações.
        </p>
      </header>

      {user && (
        <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6">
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

      {isLoading && !overview ? (
        <LoadingState message="Carregando indicadores globais..." />
      ) : unexpectedError && !overview ? (
        <ErrorState
          message={unexpectedError}
          onRetry={handleRetry}
          retryAriaLabel="Tentar carregar indicadores globais novamente"
        />
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
              <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                Academias
              </p>
              {overview?.academies.status === 'error' ? (
                <div className="mt-2">
                  <ErrorState
                    variant="compact"
                    message={overview.academies.message}
                    onRetry={handleRetry}
                    retryAriaLabel="Recarregar academias"
                  />
                </div>
              ) : (
                <>
                  <p className="mt-2 text-3xl font-bold text-ink">
                    {academiesActive ?? '—'}
                    <span className="ml-1 text-base font-medium text-ink-subtle">
                      / {academiesTotal ?? '—'}
                    </span>
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">ativas no momento</p>
                </>
              )}
              <Link
                to={ROUTES.adminAcademies}
                className="mt-4 inline-block text-sm font-semibold text-brand hover:text-brand-hover focus-visible:underline focus-visible:outline-none"
              >
                Gerenciar academias →
              </Link>
            </div>

            <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
              <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                Biblioteca padrão
              </p>
              {overview?.exercises.status === 'error' ? (
                <div className="mt-2">
                  <ErrorState
                    variant="compact"
                    message={overview.exercises.message}
                    onRetry={handleRetry}
                    retryAriaLabel="Recarregar exercícios padrão"
                  />
                </div>
              ) : (
                <>
                  <p className="mt-2 text-3xl font-bold text-ink">
                    {exercisesActive ?? '—'}
                    <span className="ml-1 text-base font-medium text-ink-subtle">
                      / {exercisesTotal ?? '—'}
                    </span>
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">exercícios ativos</p>
                </>
              )}
              <Link
                to={ROUTES.adminExercises}
                className="mt-4 inline-block text-sm font-semibold text-brand hover:text-brand-hover focus-visible:underline focus-visible:outline-none"
              >
                Abrir biblioteca →
              </Link>
            </div>

            <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
              <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                Contas globais
              </p>
              {overview?.users.status === 'error' ? (
                <div className="mt-2">
                  <ErrorState
                    variant="compact"
                    message={overview.users.message}
                    onRetry={handleRetry}
                    retryAriaLabel="Recarregar contas"
                  />
                </div>
              ) : (
                <>
                  <p className="mt-2 text-3xl font-bold text-ink">
                    {usersTotal ?? '—'}
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">usuários registrados</p>
                </>
              )}
              <Link
                to={ROUTES.adminUsersAudit}
                className="mt-4 inline-block text-sm font-semibold text-brand hover:text-brand-hover focus-visible:underline focus-visible:outline-none"
              >
                Ver contas →
              </Link>
            </div>

            <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
              <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                Auditoria
              </p>
              {overview?.auditEvents.status === 'error' ? (
                <div className="mt-2">
                  <ErrorState
                    variant="compact"
                    message={overview.auditEvents.message}
                    onRetry={handleRetry}
                    retryAriaLabel="Recarregar auditoria"
                  />
                </div>
              ) : (
                <>
                  <p className="mt-2 text-3xl font-bold text-ink">
                    {auditTotal ?? '—'}
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">eventos sem PII</p>
                </>
              )}
              <Link
                to={ROUTES.adminUsersAudit}
                className="mt-4 inline-block text-sm font-semibold text-brand hover:text-brand-hover focus-visible:underline focus-visible:outline-none"
              >
                Ver trilha →
              </Link>
            </div>
          </div>

          <section
            aria-labelledby="recent-audit-heading"
            className="space-y-3 rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
          >
            <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <h2
                  id="recent-audit-heading"
                  className="text-lg font-semibold text-ink"
                >
                  Eventos recentes de auditoria
                </h2>
                <p className="text-xs text-ink-muted">
                  Apenas identificadores, enums e datas — sem dados pessoais nem conteúdo de fichas.
                </p>
              </div>
              <Link
                to={ROUTES.adminUsersAudit}
                className={buttonClasses('secondary', 'sm')}
              >
                Abrir auditoria completa
              </Link>
            </div>

            {overview?.auditEvents.status === 'error' ? (
              <ErrorState
                variant="compact"
                message={overview.auditEvents.message}
                onRetry={handleRetry}
                retryAriaLabel="Tentar novamente auditoria recente"
              />
            ) : overview?.auditEvents.status === 'ok' &&
              overview.auditEvents.data.items.length === 0 ? (
              <EmptyState
                variant="compact"
                headingLevel="h3"
                title="Nenhum evento registrado ainda"
                description="Ações administrativas em academias, vínculos, fichas e contas aparecerão aqui."
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[36rem] border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-border-default text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                      <th className="py-2 pr-4">Data</th>
                      <th className="py-2 pr-4">Ação</th>
                      <th className="py-2 pr-4">Recurso</th>
                      <th className="py-2 pr-4">Origem</th>
                      <th className="py-2">Academia</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border-default">
                    {overview?.auditEvents.status === 'ok' &&
                      overview.auditEvents.data.items.map((event) => (
                        <tr key={event.id}>
                          <td className="py-2.5 pr-4 whitespace-nowrap text-ink-muted">
                            {formatAdminDateTime(event.occurredAt)}
                          </td>
                          <td className="py-2.5 pr-4 font-medium text-ink">
                            {AUDIT_ACTION_LABELS[event.action]}
                          </td>
                          <td className="py-2.5 pr-4 text-ink-muted">
                            {AUDIT_TARGET_LABELS[event.targetType]}
                          </td>
                          <td className="py-2.5 pr-4 text-ink-muted">
                            {AUDIT_ORIGIN_LABELS[event.origin]}
                          </td>
                          <td className="py-2.5 font-mono text-xs text-ink-subtle">
                            {shortenId(event.academyId)}
                          </td>
                        </tr>
                      ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </section>
  );
}
