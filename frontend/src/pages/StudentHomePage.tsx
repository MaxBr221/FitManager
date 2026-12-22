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
import { fetchStudentDashboardData } from '../student/api.ts';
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

const UPCOMING_SHORTCUTS = [
  { title: 'Calendário e frequência', description: 'Acompanhe evolução e constância.' },
] as const;

function SectionError({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div
      role="alert"
      className="flex flex-col items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700 sm:flex-row sm:items-center sm:justify-between"
    >
      <span>{message}</span>
      <button
        type="button"
        onClick={onRetry}
        className="shrink-0 rounded-md border border-red-300 bg-white px-2.5 py-1 text-xs font-semibold text-red-700 transition hover:bg-red-100 focus:ring-2 focus:ring-red-400/40 focus:outline-none"
      >
        Tentar novamente
      </button>
    </div>
  );
}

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
        <div className="mx-auto flex max-w-5xl flex-col gap-4 px-4 py-5 sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <div>
            <p className="text-xs font-semibold tracking-wide text-slate-500 uppercase">
              FitManager · Área do Aluno
            </p>
            <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
              Olá, {firstName}
            </h1>
            {activeMembership && availableMemberships.length === 1 && (
              <p className="mt-0.5 text-sm text-slate-600">
                {activeMembership.academyName}
              </p>
            )}
          </div>

          <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
            {availableMemberships.length > 1 && (
              <div className="flex items-center gap-2">
                <label
                  htmlFor="academy-select"
                  className="text-sm font-medium text-slate-600"
                >
                  Academia ativa
                </label>
                <select
                  id="academy-select"
                  value={activeAcademyId ?? ''}
                  onChange={(event) => selectAcademy(event.target.value)}
                  className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none"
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
              className="self-start rounded-lg border border-slate-300 bg-white px-3.5 py-1.5 text-sm font-medium text-slate-700 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/30 focus:outline-none sm:self-auto"
            >
              Sair
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-5xl space-y-6 px-4 py-6 sm:px-6 sm:py-8">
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
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando seu painel de treinos...
          </div>
        )}

        {dashboard?.activeSession.error && (
          <SectionError
            message={dashboard.activeSession.error}
            onRetry={handleRetry}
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
              className="mt-3 inline-flex rounded-lg bg-amber-900 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-amber-800 focus:ring-2 focus:ring-amber-900/30 focus:outline-none sm:mt-0"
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
              <div className="flex items-center justify-between">
                <h2
                  id="metrics-heading"
                  className="text-sm font-semibold tracking-wide text-slate-600 uppercase"
                >
                  Frequência (últimos 30 dias)
                </h2>
                {isLoading && (
                  <span role="status" className="text-xs text-slate-500">
                    Atualizando...
                  </span>
                )}
              </div>

              {dashboard.frequency.error ? (
                <SectionError
                  message={dashboard.frequency.error}
                  onRetry={handleRetry}
                />
              ) : (
                <div className="grid grid-cols-2 gap-3 lg:grid-cols-4 lg:gap-4">
                  <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Sessões concluídas
                    </p>
                    <p className="mt-2 text-2xl font-bold text-slate-900">
                      {frequency?.totalCompletedSessions ?? 0}
                    </p>
                  </div>
                  <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Dias treinados
                    </p>
                    <p className="mt-2 text-2xl font-bold text-slate-900">
                      {frequency?.distinctTrainingDays ?? 0}
                    </p>
                  </div>
                  <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Média semanal
                    </p>
                    <p className="mt-2 text-2xl font-bold text-slate-900">
                      {formatWeeklyAverage(
                        frequency?.averageSessionsPerWeek ?? 0,
                      )}
                    </p>
                  </div>
                  <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                    <p className="text-xs font-medium text-slate-500">
                      Sequência atual
                    </p>
                    <p className="mt-2 text-2xl font-bold text-slate-900">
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
                className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-2"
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
                    <SectionError
                      message={dashboard.currentPlan.error}
                      onRetry={handleRetry}
                    />
                  ) : currentPlan ? (
                    <div className="space-y-3">
                      <div>
                        <p className="text-xl font-bold text-slate-900">
                          {currentPlan.title}
                        </p>
                        {currentPlan.goal && (
                          <p className="mt-1 text-sm text-slate-600">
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
                        <p className="rounded-xl bg-slate-50 p-3 text-sm text-slate-600">
                          {currentPlan.notes}
                        </p>
                      )}
                      <Link
                        to={ROUTES.studentWorkoutPlan}
                        className="inline-flex text-sm font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900"
                      >
                        Ver ficha e treinos disponíveis →
                      </Link>
                    </div>
                  ) : (
                    <div className="rounded-xl border border-dashed border-slate-300 bg-slate-50 p-5 text-sm text-slate-600">
                      Nenhuma ficha liberada vigente no momento. Quando seu
                      profissional liberar seu treino, ele aparecerá aqui.
                    </div>
                  )}
                </div>
              </section>

              <section
                aria-labelledby="profile-heading"
                className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm"
              >
                <h2
                  id="profile-heading"
                  className="text-lg font-semibold text-slate-900"
                >
                  Meu perfil
                </h2>

                <div className="mt-4">
                  {dashboard.profile.error ? (
                    <SectionError
                      message={dashboard.profile.error}
                      onRetry={handleRetry}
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
                    </dl>
                  )}
                </div>
              </section>
            </div>

            <section
              aria-labelledby="recent-heading"
              className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm"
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
                  className="text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900"
                >
                  Ver histórico completo →
                </Link>
              </div>

              <div className="mt-4">
                {dashboard.recentSessions.error ? (
                  <SectionError
                    message={dashboard.recentSessions.error}
                    onRetry={handleRetry}
                  />
                ) : recentSessions.length === 0 ? (
                  <div className="rounded-xl border border-dashed border-slate-300 bg-slate-50 p-5 text-sm text-slate-600">
                    Nenhuma sessão registrada ainda. Assim que você iniciar seu
                    primeiro treino, seu histórico aparecerá aqui.
                  </div>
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
                              className="text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 hover:decoration-slate-900"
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
                {UPCOMING_SHORTCUTS.map((shortcut) => (
                  <div
                    key={shortcut.title}
                    aria-disabled="true"
                    className="rounded-2xl border border-slate-200 bg-white/70 p-4 text-slate-500"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <p className="text-sm font-semibold text-slate-700">
                        {shortcut.title}
                      </p>
                      <span className="shrink-0 rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                        Em breve
                      </span>
                    </div>
                    <p className="mt-1.5 text-xs text-slate-500">
                      {shortcut.description}
                    </p>
                  </div>
                ))}
              </div>
            </section>
          </>
        )}
      </main>
    </div>
  );
}
