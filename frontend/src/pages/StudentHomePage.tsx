import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import {
  buildStudentSessionRoute,
  getMembershipsForRole,
  ROUTES,
} from '../auth/authorization.ts';
import { StartSessionAlert } from '../components/StartSessionAlert.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import {
  fetchStudentDashboardData,
  fetchUnreadNotificationsCount,
} from '../student/api.ts';
import {
  formatDateTime,
  formatExperienceLevel,
  formatFirstName,
  formatValidityRange,
  formatVolumeKg,
  formatWeeklyAverage,
  getSessionStatusMeta,
} from '../student/format.ts';
import type { StudentDashboardData } from '../student/types.ts';
import { useStartWorkoutSession } from '../student/useStartWorkoutSession.ts';

/** Painel inicial responsivo da Área do Aluno (ALP-01). */
export function StudentHomePage() {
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

  const [dashboardState, setDashboardState] = useState<{
    academyId: string;
    data: StudentDashboardData;
  } | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [reloadKey, setReloadKey] = useState(0);
  const [unreadNotifications, setUnreadNotifications] = useState<number>(0);
  const startSession = useStartWorkoutSession(activeAcademyId);

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);

    fetchStudentDashboardData({
      accessToken,
      academyId: activeAcademyId,
      signal: controller.signal,
    })
      .then((result) => {
        if (controller.signal.aborted) {
          return;
        }
        setDashboardState({ academyId: activeAcademyId, data: result });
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
        setIsLoading(false);
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, reloadKey, clearSession, navigate]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setUnreadNotifications(0);
      return;
    }

    const controller = new AbortController();
    fetchUnreadNotificationsCount({
      accessToken,
      academyId: activeAcademyId,
      signal: controller.signal,
    })
      .then((result) => {
        if (!controller.signal.aborted) {
          setUnreadNotifications(result.unreadCount);
        }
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
        // Best-effort: badge de notificações não deve bloquear o painel inicial.
        setUnreadNotifications(0);
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, reloadKey, clearSession, navigate]);

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  function handleRetry() {
    setReloadKey((current) => current + 1);
  }

  const dashboard =
    dashboardState && dashboardState.academyId === activeAcademyId
      ? dashboardState.data
      : null;

  const displayName =
    dashboard?.profile.data?.registration.name ?? user?.name ?? 'Aluno';
  const firstName = formatFirstName(displayName);
  const activeSession = dashboard?.activeSession.data ?? null;
  const currentPlan = dashboard?.currentPlan.data ?? null;
  const frequency = dashboard?.frequency.data ?? null;
  const recentSessions = dashboard?.recentSessions.data?.items ?? [];
  const profile = dashboard?.profile.data ?? null;
  const validityLabel = currentPlan
    ? formatValidityRange(currentPlan.startsOn, currentPlan.endsOn)
    : null;

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-col gap-3 px-4 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-4 sm:px-6 sm:py-5">
          <div className="min-w-0">
            <p className="text-xs font-semibold tracking-wide text-slate-500 uppercase">
              FitManager · Área do Aluno
            </p>
            <h1 className="mt-1 break-words text-xl font-bold tracking-tight text-slate-900 sm:text-2xl">
              Olá, {firstName}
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
                  onChange={(event) => selectAcademy(event.target.value)}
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

            <Link
              to={ROUTES.studentNotifications}
              aria-label={
                unreadNotifications > 0
                  ? `Notificações (${unreadNotifications} ${
                      unreadNotifications === 1 ? 'não lida' : 'não lidas'
                    })`
                  : 'Notificações'
              }
              className="inline-flex min-h-11 items-center gap-2 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/30 focus:outline-none sm:min-h-0 sm:self-auto sm:py-1.5"
            >
              <span>Notificações</span>
              {unreadNotifications > 0 && (
                <span className="inline-flex min-w-5 items-center justify-center rounded-full bg-slate-900 px-1.5 py-0.5 text-[11px] font-bold text-white">
                  {unreadNotifications > 99 ? '99+' : unreadNotifications}
                </span>
              )}
            </Link>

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
        {startSession.startError && (
          <StartSessionAlert
            message={startSession.startError}
            hasActiveConflict={startSession.hasActiveConflict}
            isResolvingActive={startSession.isResolvingActive}
            onContinueActive={() => void startSession.goToActiveSession()}
            onDismiss={startSession.clearStartError}
          />
        )}

        {isLoading && !dashboard && (
          <LoadingState message="Carregando seu painel de treinos..." />
        )}

        {dashboard?.activeSession.error && (
          <ErrorState
            variant="compact"
            message={dashboard.activeSession.error}
            onRetry={handleRetry}
            retryAriaLabel="Tentar novamente carregar treino em andamento"
          />
        )}

        {activeSession && (
          <section
            aria-label="Treino em andamento"
            className="rounded-2xl border border-amber-200 bg-amber-50 p-5 shadow-sm sm:flex sm:items-center sm:justify-between"
          >
            <div>
              <p className="text-xs font-semibold tracking-wide text-amber-800 uppercase">
                Treino em andamento
              </p>
              <p className="mt-1 text-base font-semibold text-amber-950">
                {activeSession.summary.prescribedExercisesCount > 0
                  ? `${activeSession.summary.completedPrescribedExercisesCount} de ${activeSession.summary.prescribedExercisesCount} exercícios concluídos`
                  : 'Sessão avulsa em andamento'}
              </p>
              <p className="mt-0.5 text-sm text-amber-900/80">
                Iniciado em {formatDateTime(activeSession.startedAt)} ·{' '}
                {activeSession.summary.completedSetsCount}{' '}
                {activeSession.summary.completedSetsCount === 1
                  ? 'série registrada'
                  : 'séries registradas'}
              </p>
            </div>
            <Link
              to={buildStudentSessionRoute(activeSession.id)}
              className="mt-3 inline-flex min-h-11 w-full items-center justify-center rounded-lg bg-amber-900 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-amber-800 focus:ring-2 focus:ring-amber-900/30 focus:outline-none sm:mt-0 sm:min-h-0 sm:w-auto"
            >
              Continuar treino →
            </Link>
          </section>
        )}

        {dashboard && (
          <>
            <section
              aria-labelledby="metrics-heading"
              className="space-y-3"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2
                  id="metrics-heading"
                  className="text-sm font-semibold tracking-wide text-slate-600 uppercase"
                >
                  Frequência (últimos 30 dias)
                </h2>
                <div className="flex items-center gap-3">
                  {isLoading && (
                    <span role="status" className="text-xs text-ink-subtle">
                      Atualizando...
                    </span>
                  )}
                  <Link
                    to={ROUTES.studentFrequency}
                    className="inline-flex min-h-11 items-center text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900 sm:min-h-0"
                  >
                    Ver calendário →
                  </Link>
                </div>
              </div>

              {dashboard.frequency.error ? (
                <ErrorState
                  variant="compact"
                  message={dashboard.frequency.error}
                  onRetry={handleRetry}
                  retryAriaLabel="Tentar novamente carregar frequência"
                />
              ) : (
                <div className="grid grid-cols-2 gap-3 lg:grid-cols-4 lg:gap-4">
                  <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Sessões concluídas
                    </p>
                    <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                      {frequency?.totalCompletedSessions ?? 0}
                    </p>
                  </div>
                  <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Dias treinados
                    </p>
                    <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                      {frequency?.distinctTrainingDays ?? 0}
                    </p>
                  </div>
                  <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Média semanal
                    </p>
                    <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                      {formatWeeklyAverage(
                        frequency?.averageSessionsPerWeek ?? 0,
                      )}
                    </p>
                  </div>
                  <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Sequência atual
                    </p>
                    <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                      {frequency?.currentStreakDays ?? 0}{' '}
                      {(frequency?.currentStreakDays ?? 0) === 1
                        ? 'dia'
                        : 'dias'}
                    </p>
                  </div>
                </div>
              )}
            </section>

            <div className="grid gap-6 lg:grid-cols-3">
              <section
                aria-labelledby="plan-heading"
                className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6 lg:col-span-2"
              >
                <div className="flex items-center justify-between gap-2">
                  <h2
                    id="plan-heading"
                    className="text-lg font-semibold text-slate-900"
                  >
                    Ficha atual
                  </h2>
                  {currentPlan && (
                    <span className="inline-flex rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700 ring-1 ring-emerald-200">
                      Liberada
                    </span>
                  )}
                </div>

                <div className="mt-4">
                  {dashboard.currentPlan.error ? (
                    <ErrorState
                      variant="compact"
                      message={dashboard.currentPlan.error}
                      onRetry={handleRetry}
                      retryAriaLabel="Tentar novamente carregar ficha atual"
                    />
                  ) : currentPlan ? (
                    <div className="space-y-3">
                      <div>
                        <p className="break-words text-xl font-bold text-slate-900">
                          {currentPlan.title}
                        </p>
                        {currentPlan.goal && (
                          <p className="mt-1 break-words text-sm text-slate-600">
                            {currentPlan.goal}
                          </p>
                        )}
                      </div>
                      {validityLabel && (
                        <p className="text-sm text-slate-500">
                          Vigência:{' '}
                          <span className="font-medium text-slate-700">
                            {validityLabel}
                          </span>
                        </p>
                      )}
                      {currentPlan.notes && (
                        <p className="break-words rounded-xl bg-slate-50 p-3 text-sm whitespace-pre-line text-slate-600">
                          {currentPlan.notes}
                        </p>
                      )}
                      <Link
                        to={ROUTES.studentWorkoutPlan}
                        className="inline-flex min-h-11 items-center text-sm font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900 sm:min-h-0"
                      >
                        Ver ficha e treinos disponíveis →
                      </Link>
                    </div>
                  ) : (
                    <EmptyState
                      variant="compact"
                      description="Nenhuma ficha liberada vigente no momento. Quando seu profissional liberar seu treino, ele aparecerá aqui."
                    />
                  )}
                </div>
              </section>

              <section
                aria-labelledby="profile-heading"
                className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
              >
                <h2
                  id="profile-heading"
                  className="text-lg font-semibold text-slate-900"
                >
                  Meu perfil
                </h2>

                <div className="mt-4">
                  {dashboard.profile.error ? (
                    <ErrorState
                      variant="compact"
                      message={dashboard.profile.error}
                      onRetry={handleRetry}
                      retryAriaLabel="Tentar novamente carregar meu perfil"
                    />
                  ) : (
                    <dl className="space-y-3 text-sm">
                      <div>
                        <dt className="font-medium text-slate-500">Objetivo</dt>
                        <dd className="mt-0.5 text-slate-900">
                          {profile?.trainingGoal ?? 'Não informado'}
                        </dd>
                      </div>
                      <div>
                        <dt className="font-medium text-slate-500">Nível</dt>
                        <dd className="mt-0.5 text-slate-900">
                          {formatExperienceLevel(
                            profile?.experienceLevel ?? null,
                          )}
                        </dd>
                      </div>
                      <div>
                        <dt className="font-medium text-slate-500">
                          Disponibilidade
                        </dt>
                        <dd className="mt-0.5 text-slate-900">
                          {profile?.availability ?? 'Não informada'}
                        </dd>
                      </div>
                      <div className="border-t border-slate-100 pt-2">
                        <Link
                          to={ROUTES.studentAssessments}
                          className="inline-flex min-h-11 items-center text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900 sm:min-h-0"
                        >
                          Ver avaliações físicas →
                        </Link>
                      </div>
                    </dl>
                  )}
                </div>
              </section>
            </div>

            <section
              aria-labelledby="recent-heading"
              className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2
                  id="recent-heading"
                  className="text-lg font-semibold text-slate-900"
                >
                  Atividade recente
                </h2>
                <Link
                  to={ROUTES.studentHistory}
                  className="inline-flex min-h-11 items-center text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900 sm:min-h-0"
                >
                  Ver histórico completo →
                </Link>
              </div>

              <div className="mt-4">
                {dashboard.recentSessions.error ? (
                  <ErrorState
                    variant="compact"
                    message={dashboard.recentSessions.error}
                    onRetry={handleRetry}
                    retryAriaLabel="Tentar novamente carregar atividade recente"
                  />
                ) : recentSessions.length === 0 ? (
                  <EmptyState
                    variant="compact"
                    description="Nenhuma sessão registrada ainda. Assim que você iniciar seu primeiro treino, seu histórico aparecerá aqui."
                  />
                ) : (
                  <ul className="divide-y divide-slate-100">
                    {recentSessions.map((session) => {
                      const statusMeta = getSessionStatusMeta(session.status);
                      return (
                        <li
                          key={session.id}
                          className="flex flex-col gap-2 py-3 sm:flex-row sm:items-center sm:justify-between"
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
                            </div>
                            <p className="mt-0.5 text-xs text-slate-500">
                              {session.summary.completedSetsCount}{' '}
                              {session.summary.completedSetsCount === 1
                                ? 'série concluída'
                                : 'séries concluídas'}{' '}
                              · Volume:{' '}
                              {formatVolumeKg(session.summary.totalVolumeKg)}
                            </p>
                          </div>
                          <div className="flex items-center gap-3">
                            <p className="text-xs font-medium text-slate-600">
                              {session.summary.completedPrescribedExercisesCount}/
                              {session.summary.prescribedExercisesCount}{' '}
                              prescritos
                            </p>
                            <Link
                              to={buildStudentSessionRoute(session.id)}
                              className="inline-flex min-h-11 items-center text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 hover:decoration-slate-900 sm:min-h-0"
                            >
                              Detalhes →
                            </Link>
                          </div>
                        </li>
                      );
                    })}
                  </ul>
                )}
              </div>
            </section>

            <section aria-labelledby="shortcuts-heading" className="space-y-3">
              <h2
                id="shortcuts-heading"
                className="text-sm font-semibold tracking-wide text-slate-600 uppercase"
              >
                Atalhos rápidos
              </h2>
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                <Link
                  to={ROUTES.studentWorkoutPlan}
                  className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm transition hover:border-slate-300 hover:bg-slate-50 focus:ring-2 focus:ring-slate-900/20 focus:outline-none"
                >
                  <p className="text-sm font-semibold text-slate-900">
                    Ficha completa
                  </p>
                  <p className="mt-1.5 text-xs text-slate-600">
                    Divisões A, B, C e treinos disponíveis.
                  </p>
                </Link>
                {activeSession ? (
                  <Link
                    to={buildStudentSessionRoute(activeSession.id)}
                    className="rounded-2xl border border-amber-200 bg-amber-50 p-4 shadow-sm transition hover:border-amber-300 focus:ring-2 focus:ring-amber-600/20 focus:outline-none"
                  >
                    <p className="text-sm font-semibold text-amber-950">
                      Continuar treino
                    </p>
                    <p className="mt-1.5 text-xs text-amber-900/80">
                      Retome a sessão em andamento.
                    </p>
                  </Link>
                ) : (
                  <button
                    type="button"
                    disabled={startSession.startingKey !== null}
                    onClick={() => void startSession.start(null, 'free')}
                    className="rounded-2xl border border-slate-200 bg-white p-4 text-left shadow-sm transition hover:border-slate-300 hover:bg-slate-50 focus:ring-2 focus:ring-slate-900/20 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60"
                  >
                    <p className="text-sm font-semibold text-slate-900">
                      {startSession.startingKey === 'free'
                        ? 'Iniciando treino...'
                        : 'Iniciar treino avulso'}
                    </p>
                    <p className="mt-1.5 text-xs text-slate-600">
                      Comece uma sessão livre agora.
                    </p>
                  </button>
                )}
                <Link
                  to={ROUTES.studentHistory}
                  className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm transition hover:border-slate-300 hover:bg-slate-50 focus:ring-2 focus:ring-slate-900/20 focus:outline-none"
                >
                  <p className="text-sm font-semibold text-slate-900">
                    Histórico completo
                  </p>
                  <p className="mt-1.5 text-xs text-slate-600">
                    Filtre e consulte todas as sessões.
                  </p>
                </Link>
                <Link
                  to={ROUTES.studentFrequency}
                  className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm transition hover:border-slate-300 hover:bg-slate-50 focus:ring-2 focus:ring-slate-900/20 focus:outline-none"
                >
                  <p className="text-sm font-semibold text-slate-900">
                    Calendário e frequência
                  </p>
                  <p className="mt-1.5 text-xs text-slate-600">
                    Acompanhe evolução e constância.
                  </p>
                </Link>
              </div>
            </section>
          </>
        )}
      </main>
    </div>
  );
}
