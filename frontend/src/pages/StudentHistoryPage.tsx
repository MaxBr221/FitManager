import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import {
  buildStudentSessionRoute,
  getMembershipsForRole,
  ROUTES,
} from '../auth/authorization.ts';
import { StudentHistorySummaryCard } from '../components/student/StudentHistorySummaryCard.tsx';
import { fetchWorkoutSessionHistory } from '../student/api.ts';
import {
  formatDateTime,
  formatVolumeKg,
  getSessionStatusMeta,
} from '../student/format.ts';
import type {
  WorkoutSessionHistoryPageResponse,
  WorkoutSessionStatus,
} from '../student/types.ts';

const PAGE_SIZE = 10;

interface HistoryFilters {
  status: WorkoutSessionStatus | '';
  fromDate: string;
  toDate: string;
}

const EMPTY_FILTERS: HistoryFilters = {
  status: '',
  fromDate: '',
  toDate: '',
};

interface HistoryViewState {
  academyId: string;
  data: WorkoutSessionHistoryPageResponse | null;
  error: string | null;
}

/** Página de histórico paginado e filtrável das sessões de treino do aluno (ALP-08). */
export function StudentHistoryPage() {
  const {
    user,
    accessToken,
    selectedAcademyId,
    selectAcademy,
    logout,
    clearSession,
  } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'STUDENT')
    : [];
  const activeMembership =
    availableMemberships.find(
      (membership) => membership.academyId === selectedAcademyId,
    ) ?? availableMemberships[0];
  const activeAcademyId = activeMembership?.academyId ?? null;

  const [draftFilters, setDraftFilters] = useState<HistoryFilters>(EMPTY_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState<HistoryFilters>(EMPTY_FILTERS);
  const [filterError, setFilterError] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const [reloadKey, setReloadKey] = useState(0);
  const [viewState, setViewState] = useState<HistoryViewState | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  function handleAcademyChange(nextAcademyId: string) {
    setPage(0);
    setFilterError(null);
    setDraftFilters(EMPTY_FILTERS);
    setAppliedFilters(EMPTY_FILTERS);
    selectAcademy(nextAcademyId);
  }

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);

    fetchWorkoutSessionHistory(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      {
        status: appliedFilters.status || null,
        from: appliedFilters.fromDate
          ? `${appliedFilters.fromDate}T00:00:00Z`
          : null,
        to: appliedFilters.toDate
          ? `${appliedFilters.toDate}T23:59:59.999Z`
          : null,
        page,
        size: PAGE_SIZE,
      },
    )
      .then((data) => {
        if (controller.signal.aborted) {
          return;
        }
        setViewState({ academyId: activeAcademyId, data, error: null });
        setIsLoading(false);
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted || isAbortError(error)) {
          return;
        }
        if (error instanceof ApiError && error.status === 401) {
          clearSession();
          navigate(ROUTES.login, { replace: true });
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          data: null,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar seu histórico de treinos.',
        });
        setIsLoading(false);
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, appliedFilters, page, reloadKey, clearSession, navigate]);

  function handleApplyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setFilterError(null);
    if (
      draftFilters.fromDate &&
      draftFilters.toDate &&
      draftFilters.fromDate > draftFilters.toDate
    ) {
      setFilterError('A data inicial não pode ser posterior à data final.');
      return;
    }
    setPage(0);
    setAppliedFilters({ ...draftFilters });
  }

  function handleClearFilters() {
    setFilterError(null);
    setDraftFilters(EMPTY_FILTERS);
    setAppliedFilters(EMPTY_FILTERS);
    setPage(0);
  }

  const handleSummaryUnauthorized = useCallback(() => {
    clearSession();
    navigate(ROUTES.login, { replace: true });
  }, [clearSession, navigate]);

  function handleRetry() {
    setViewState(null);
    setReloadKey((current) => current + 1);
  }

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  const currentView =
    viewState && viewState.academyId === activeAcademyId ? viewState : null;
  const pageData = currentView?.data ?? null;
  const hasFilters = Boolean(
    appliedFilters.status || appliedFilters.fromDate || appliedFilters.toDate,
  );

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-col gap-3 px-4 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-4 sm:px-6 sm:py-5">
          <div className="min-w-0">
            <Link
              to={ROUTES.student}
              className="inline-flex min-h-11 items-center text-xs font-semibold tracking-wide text-slate-500 uppercase hover:text-slate-900 sm:min-h-0"
            >
              ← Voltar ao painel
            </Link>
            <h1 className="mt-0.5 break-words text-xl font-bold tracking-tight text-slate-900 sm:mt-1 sm:text-2xl">
              Histórico de treinos
            </h1>
            {activeMembership && availableMemberships.length === 1 && (
              <p className="mt-0.5 break-words text-sm text-slate-600">
                {activeMembership.academyName}
              </p>
            )}
          </div>

          <div className="flex min-w-0 flex-col gap-2 sm:flex-row sm:items-center sm:gap-3">
            {availableMemberships.length > 1 && (
              <div className="flex min-w-0 flex-col gap-1 sm:flex-row sm:items-center sm:gap-2">
                <label
                  htmlFor="academy-select"
                  className="shrink-0 text-xs font-medium text-slate-600 sm:text-sm"
                >
                  Academia ativa
                </label>
                <select
                  id="academy-select"
                  value={activeAcademyId ?? ''}
                  onChange={(event) => handleAcademyChange(event.target.value)}
                  className="min-h-11 w-full min-w-0 rounded-lg border border-slate-300 bg-white px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:w-auto sm:py-1.5 sm:text-sm"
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

            <button
              type="button"
              onClick={handleLogout}
              className="min-h-11 self-start rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/30 focus:outline-none sm:min-h-0 sm:self-auto sm:px-3.5 sm:py-1.5"
            >
              Sair
            </button>
          </div>
        </div>
      </header>

      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto max-w-5xl space-y-6 px-4 pt-5 pb-[calc(5.5rem+env(safe-area-inset-bottom))] sm:px-6 sm:py-8"
      >
        {accessToken && activeAcademyId && (
          <StudentHistorySummaryCard
            key={activeAcademyId}
            accessToken={accessToken}
            academyId={activeAcademyId}
            onUnauthorized={handleSummaryUnauthorized}
          />
        )}

        <form
          onSubmit={handleApplyFilters}
          className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"
        >
          <div className="grid gap-3 sm:grid-cols-3">
            <label
              htmlFor="history-status"
              className="block text-xs font-medium text-slate-600"
            >
              Estado
              <select
                id="history-status"
                value={draftFilters.status}
                onChange={(event) =>
                  setDraftFilters((prev) => ({
                    ...prev,
                    status: event.target.value as WorkoutSessionStatus | '',
                  }))
                }
                className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:text-sm"
              >
                <option value="">Todos</option>
                <option value="COMPLETED">Concluídas</option>
                <option value="IN_PROGRESS">Em andamento</option>
                <option value="CANCELLED">Canceladas</option>
              </select>
            </label>

            <label
              htmlFor="history-from"
              className="block min-w-0 text-xs font-medium text-slate-600"
            >
              Data inicial
              <input
                id="history-from"
                type="date"
                aria-invalid={Boolean(filterError)}
                aria-describedby={filterError ? 'history-filter-error' : undefined}
                value={draftFilters.fromDate}
                onChange={(event) =>
                  setDraftFilters((prev) => ({
                    ...prev,
                    fromDate: event.target.value,
                  }))
                }
                className="mt-1 block min-h-11 w-full min-w-0 max-w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:text-sm"
              />
            </label>

            <label
              htmlFor="history-to"
              className="block min-w-0 text-xs font-medium text-slate-600"
            >
              Data final
              <input
                id="history-to"
                type="date"
                aria-invalid={Boolean(filterError)}
                aria-describedby={filterError ? 'history-filter-error' : undefined}
                value={draftFilters.toDate}
                onChange={(event) =>
                  setDraftFilters((prev) => ({
                    ...prev,
                    toDate: event.target.value,
                  }))
                }
                className="mt-1 block min-h-11 w-full min-w-0 max-w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:text-sm"
              />
            </label>
          </div>

          {filterError && (
            <p
              id="history-filter-error"
              role="alert"
              className="mt-3 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700"
            >
              {filterError}
            </p>
          )}

          <div className="mt-4 flex flex-wrap items-center gap-2">
            <button
              type="submit"
              className="min-h-11 flex-1 rounded-lg bg-slate-900 px-4 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none sm:min-h-0 sm:flex-none"
            >
              Aplicar filtros
            </button>
            <button
              type="button"
              onClick={handleClearFilters}
              className="min-h-11 flex-1 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:flex-none"
            >
              Limpar
            </button>
          </div>
        </form>

        {isLoading && !currentView && (
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando histórico de treinos...
          </div>
        )}

        {currentView?.error && (
          <div
            role="alert"
            className="flex flex-col items-start gap-2 rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-700 sm:flex-row sm:items-center sm:justify-between"
          >
            <span>{currentView.error}</span>
            <button
              type="button"
              onClick={handleRetry}
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 transition hover:bg-red-100 sm:min-h-0 sm:px-3 sm:py-1.5"
            >
              Tentar novamente
            </button>
          </div>
        )}

        {pageData && !currentView?.error && (
          <section className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <p className="text-sm text-slate-600">
                <span className="font-semibold text-slate-900">
                  {pageData.totalElements}
                </span>{' '}
                {pageData.totalElements === 1
                  ? 'sessão encontrada'
                  : 'sessões encontradas'}
              </p>
              {isLoading && (
                <span role="status" className="text-xs text-slate-500">
                  Atualizando...
                </span>
              )}
            </div>

            {pageData.items.length === 0 ? (
              <div className="rounded-xl border border-dashed border-slate-300 bg-slate-50 p-6 text-center text-sm text-slate-600">
                {hasFilters
                  ? 'Nenhuma sessão encontrada para os filtros selecionados.'
                  : 'Você ainda não registrou nenhuma sessão de treino.'}
              </div>
            ) : (
              <ul className="divide-y divide-slate-100">
                {pageData.items.map((session) => {
                  const statusMeta = getSessionStatusMeta(session.status);
                  return (
                    <li
                      key={session.id}
                      className="flex flex-col gap-2 py-4 sm:flex-row sm:items-center sm:justify-between"
                    >
                      <div>
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="text-sm font-semibold text-slate-900">
                            {formatDateTime(session.startedAt)}
                          </span>
                          <span
                            className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ring-1 ${statusMeta.badgeClassName}`}
                          >
                            {statusMeta.label}
                          </span>
                          {session.workoutDayId === null && (
                            <span className="inline-flex rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                              Sessão avulsa
                            </span>
                          )}
                        </div>
                        <p className="mt-1 text-xs text-slate-500">
                          {session.summary.completedSetsCount}{' '}
                          {session.summary.completedSetsCount === 1
                            ? 'série concluída'
                            : 'séries concluídas'}{' '}
                          · Volume:{' '}
                          {formatVolumeKg(session.summary.totalVolumeKg)} ·{' '}
                          {session.summary.completedPrescribedExercisesCount}/
                          {session.summary.prescribedExercisesCount} prescritos
                        </p>
                      </div>
                      <Link
                        to={buildStudentSessionRoute(session.id)}
                        className="inline-flex min-h-11 shrink-0 items-center text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900 sm:min-h-0"
                      >
                        Ver detalhes →
                      </Link>
                    </li>
                  );
                })}
              </ul>
            )}

            {pageData.totalPages > 1 && (
              <nav
                aria-label="Paginação do histórico"
                className="mt-6 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-4 text-sm"
              >
                <button
                  type="button"
                  disabled={page <= 0 || isLoading}
                  onClick={() => setPage((current) => Math.max(0, current - 1))}
                  className="min-h-11 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-0 sm:px-3 sm:py-1.5"
                >
                  ← Anterior
                </button>
                <span className="text-xs text-slate-600">
                  Página {pageData.page + 1} de {pageData.totalPages}
                </span>
                <button
                  type="button"
                  disabled={page + 1 >= pageData.totalPages || isLoading}
                  onClick={() => setPage((current) => current + 1)}
                  className="min-h-11 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-0 sm:px-3 sm:py-1.5"
                >
                  Próxima →
                </button>
              </nav>
            )}
          </section>
        )}
      </main>
    </div>
  );
}
