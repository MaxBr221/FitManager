import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import {
  buildStudentWorkoutDayRoute,
  getMembershipsForRole,
  ROUTES,
} from '../auth/authorization.ts';
import { StartSessionAlert } from '../components/StartSessionAlert.tsx';
import { StudentBottomNav } from '../components/StudentBottomNav.tsx';
import {
  fetchCurrentWorkoutPlan,
  fetchCurrentWorkoutPlanDays,
} from '../student/api.ts';
import { formatValidityRange } from '../student/format.ts';
import type {
  StudentWorkoutDayResponse,
  WorkoutPlanResponse,
} from '../student/types.ts';
import { useStartWorkoutSession } from '../student/useStartWorkoutSession.ts';

interface PlanViewState {
  academyId: string;
  plan: WorkoutPlanResponse | null;
  days: StudentWorkoutDayResponse[];
  error: string | null;
}

/** Exibe a ficha atual liberada e as divisões de treino disponíveis do aluno (ALP-02). */
export function StudentWorkoutPlanPage() {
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

  const [viewState, setViewState] = useState<PlanViewState | null>(null);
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

    Promise.all([
      fetchCurrentWorkoutPlan({
        accessToken,
        academyId: activeAcademyId,
        signal: controller.signal,
      }),
      fetchCurrentWorkoutPlanDays({
        accessToken,
        academyId: activeAcademyId,
        signal: controller.signal,
      }),
    ])
      .then(([plan, days]) => {
        if (controller.signal.aborted) {
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          plan,
          days: days ?? [],
          error: null,
        });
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
          plan: null,
          days: [],
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar sua ficha de treino.',
        });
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
    setViewState(null);
    setReloadKey((current) => current + 1);
  }

  const currentView =
    viewState && viewState.academyId === activeAcademyId ? viewState : null;
  const plan = currentView?.plan ?? null;
  const days = currentView?.days ?? [];
  const validityLabel = plan
    ? formatValidityRange(plan.startsOn, plan.endsOn)
    : null;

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
              Ficha atual e treinos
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

      <main className="mx-auto max-w-5xl space-y-6 px-4 pt-5 pb-[calc(5.5rem+env(safe-area-inset-bottom))] sm:px-6 sm:py-8">
        {startSession.startError && (
          <StartSessionAlert
            message={startSession.startError}
            hasActiveConflict={startSession.hasActiveConflict}
            isResolvingActive={startSession.isResolvingActive}
            onContinueActive={() => void startSession.goToActiveSession()}
            onDismiss={startSession.clearStartError}
          />
        )}

        {isLoading && !currentView && (
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando sua ficha de treino...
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
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 transition hover:bg-red-100 focus:ring-2 focus:ring-red-400/40 focus:outline-none sm:min-h-0 sm:px-3 sm:py-1.5"
            >
              Tentar novamente
            </button>
          </div>
        )}

        {currentView && !currentView.error && !plan && (
          <section className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center shadow-sm">
            <h2 className="text-lg font-semibold text-slate-900">
              Nenhuma ficha liberada vigente
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Assim que seu profissional liberar uma ficha de treino para você,
              as divisões disponíveis aparecerão aqui.
            </p>
            <Link
              to={ROUTES.student}
              className="mt-5 inline-flex min-h-11 items-center rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800 sm:min-h-0"
            >
              Voltar ao painel
            </Link>
          </section>
        )}

        {currentView && !currentView.error && plan && (
          <>
            <section className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="break-words text-xl font-bold text-slate-900">
                  {plan.title}
                </h2>
                <span className="inline-flex rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700 ring-1 ring-emerald-200">
                  Liberada
                </span>
              </div>
              {plan.goal && (
                <p className="mt-2 break-words text-sm text-slate-600">{plan.goal}</p>
              )}
              {validityLabel && (
                <p className="mt-2 text-sm text-slate-500">
                  Vigência:{' '}
                  <span className="font-medium text-slate-700">
                    {validityLabel}
                  </span>
                </p>
              )}
              {plan.notes && (
                <p className="mt-4 break-words rounded-xl bg-slate-50 p-3 text-sm whitespace-pre-line text-slate-600">
                  {plan.notes}
                </p>
              )}
            </section>

            <section aria-labelledby="days-heading" className="space-y-3">
              <h2
                id="days-heading"
                className="text-sm font-semibold tracking-wide text-slate-600 uppercase"
              >
                Treinos disponíveis
              </h2>

              {days.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-6 text-sm text-slate-600">
                  Nenhuma divisão disponível nesta ficha no momento.
                </div>
              ) : (
                <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                  {days.map((day) => (
                    <li
                      key={day.id}
                      className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"
                    >
                      <div>
                        <div className="flex items-center justify-between gap-2">
                          <span className="inline-flex h-8 min-w-8 items-center justify-center rounded-lg bg-slate-900 px-2 text-sm font-bold text-white">
                            {day.divisionCode}
                          </span>
                          <span className="text-xs font-medium text-slate-500">
                            {day.exercisesCount}{' '}
                            {day.exercisesCount === 1
                              ? 'exercício'
                              : 'exercícios'}
                          </span>
                        </div>
                        <h3 className="mt-3 break-words text-base font-semibold text-slate-900">
                          {day.title}
                        </h3>
                        {day.notes && (
                          <p className="mt-1.5 break-words text-sm whitespace-pre-line text-slate-600">
                            {day.notes}
                          </p>
                        )}
                      </div>

                      <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3">
                        <Link
                          to={buildStudentWorkoutDayRoute(day.id)}
                          className="inline-flex min-h-11 items-center text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 transition hover:decoration-slate-900 sm:min-h-0"
                        >
                          Ver exercícios →
                        </Link>
                        <button
                          type="button"
                          disabled={startSession.startingKey !== null}
                          onClick={() => void startSession.start(day.id)}
                          className="min-h-11 rounded-lg bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60 sm:min-h-0 sm:px-3 sm:py-1.5"
                        >
                          {startSession.startingKey === day.id
                            ? 'Iniciando...'
                            : 'Iniciar treino'}
                        </button>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          </>
        )}
      </main>

      <StudentBottomNav />
    </div>
  );
}
