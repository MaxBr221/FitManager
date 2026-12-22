import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { ExerciseVideoEmbed } from '../components/ExerciseVideoEmbed.tsx';
import {
  fetchCurrentWorkoutPlanDayExercises,
  fetchWorkoutSessionById,
} from '../student/api.ts';
import {
  formatDateTime,
  formatRestSeconds,
  formatSuggestedLoadKg,
  formatVolumeKg,
  getExecutedExerciseStatusMeta,
  getSessionStatusMeta,
} from '../student/format.ts';
import type {
  ExerciseSummary,
  WorkoutSessionDetailResponse,
} from '../student/types.ts';

interface SessionViewState {
  academyId: string;
  sessionId: string;
  session: WorkoutSessionDetailResponse | null;
  exerciseCatalog: Record<string, ExerciseSummary>;
  notFound: boolean;
  error: string | null;
}

/** Exibe uma sessão de treino iniciada com snapshot prescrito e execução real (ALP-05). */
export function StudentSessionPage() {
  const { sessionId } = useParams<{ sessionId: string }>();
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

  const [viewState, setViewState] = useState<SessionViewState | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId || !sessionId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);

    fetchWorkoutSessionById(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      sessionId,
    )
      .then(async (session) => {
        if (controller.signal.aborted) {
          return;
        }
        let exerciseCatalog: Record<string, ExerciseSummary> = {};
        if (session.workoutDayId) {
          try {
            const prescribed = await fetchCurrentWorkoutPlanDayExercises(
              {
                accessToken,
                academyId: activeAcademyId,
                signal: controller.signal,
              },
              session.workoutDayId,
            );
            exerciseCatalog = Object.fromEntries(
              prescribed.map((item) => [item.exerciseId, item.exercise]),
            );
          } catch (error: unknown) {
            if (isAbortError(error)) {
              throw error;
            }
            if (error instanceof ApiError && error.status === 401) {
              throw error;
            }
            // Best-effort: nomes continuam fallback se a divisão mudou ou não está mais vigente.
          }
        }
        if (controller.signal.aborted) {
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          sessionId,
          session,
          exerciseCatalog,
          notFound: false,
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
        if (error instanceof ApiError && error.status === 404) {
          setViewState({
            academyId: activeAcademyId,
            sessionId,
            session: null,
            exerciseCatalog: {},
            notFound: true,
            error: null,
          });
          setIsLoading(false);
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          sessionId,
          session: null,
          exerciseCatalog: {},
          notFound: false,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar a sessão de treino.',
        });
        setIsLoading(false);
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, sessionId, reloadKey, clearSession, navigate]);

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  function handleRetry() {
    setViewState(null);
    setReloadKey((current) => current + 1);
  }

  const currentView =
    viewState &&
    viewState.academyId === activeAcademyId &&
    viewState.sessionId === sessionId
      ? viewState
      : null;
  const session = currentView?.session ?? null;
  const statusMeta = session ? getSessionStatusMeta(session.status) : null;

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-col gap-4 px-4 py-5 sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <div>
            <Link
              to={ROUTES.student}
              className="text-xs font-semibold tracking-wide text-slate-500 uppercase hover:text-slate-900"
            >
              ← Voltar ao painel
            </Link>
            <div className="mt-1 flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Sessão de treino
              </h1>
              {statusMeta && (
                <span
                  className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ${statusMeta.badgeClassName}`}
                >
                  {statusMeta.label}
                </span>
              )}
            </div>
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
        {isLoading && !currentView && (
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando sessão de treino...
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
              className="shrink-0 rounded-lg border border-red-300 bg-white px-3 py-1.5 text-xs font-semibold text-red-700 transition hover:bg-red-100 focus:ring-2 focus:ring-red-400/40 focus:outline-none"
            >
              Tentar novamente
            </button>
          </div>
        )}

        {currentView?.notFound && (
          <section className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center shadow-sm">
            <h2 className="text-lg font-semibold text-slate-900">
              Sessão não encontrada
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Esta sessão não pertence à academia selecionada ou não está mais
              disponível.
            </p>
            <Link
              to={ROUTES.student}
              className="mt-5 inline-flex rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800"
            >
              Voltar ao painel
            </Link>
          </section>
        )}

        {session && (
          <>
            <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="text-sm font-medium text-slate-600">
                  Iniciada em{' '}
                  <span className="font-semibold text-slate-900">
                    {formatDateTime(session.startedAt)}
                  </span>
                </p>
                {session.workoutDayId === null && (
                  <span className="inline-flex rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700 ring-1 ring-slate-200">
                    Sessão avulsa
                  </span>
                )}
              </div>

              {session.notes && (
                <p className="mt-3 rounded-xl bg-slate-50 p-3 text-sm whitespace-pre-line text-slate-700">
                  {session.notes}
                </p>
              )}

              <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
                <div className="rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Exercícios prescritos
                  </dt>
                  <dd className="mt-0.5 text-lg font-bold text-slate-900">
                    {session.summary.completedPrescribedExercisesCount}/
                    {session.summary.prescribedExercisesCount}
                  </dd>
                </div>
                <div className="rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Exercícios extras
                  </dt>
                  <dd className="mt-0.5 text-lg font-bold text-slate-900">
                    {session.summary.extraExercisesCount}
                  </dd>
                </div>
                <div className="rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Séries concluídas
                  </dt>
                  <dd className="mt-0.5 text-lg font-bold text-slate-900">
                    {session.summary.completedSetsCount}
                  </dd>
                </div>
                <div className="rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Volume total
                  </dt>
                  <dd className="mt-0.5 text-lg font-bold text-slate-900">
                    {formatVolumeKg(session.summary.totalVolumeKg)}
                  </dd>
                </div>
              </dl>

              {session.status === 'IN_PROGRESS' && (
                <p className="mt-4 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-900">
                  O registro de séries executadas e a finalização da sessão
                  entram nas próximas etapas (ALP-06 e ALP-07).
                </p>
              )}
            </section>

            <section aria-labelledby="session-exercises-heading" className="space-y-3">
              <h2
                id="session-exercises-heading"
                className="text-sm font-semibold tracking-wide text-slate-600 uppercase"
              >
                Exercícios da sessão
              </h2>

              {session.exercises.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-600 shadow-sm">
                  Sessão avulsa iniciada sem exercícios ainda.
                </div>
              ) : (
                <ol className="space-y-4">
                  {session.exercises.map((item) => {
                    const catalogExercise =
                      currentView?.exerciseCatalog[item.exerciseId] ?? null;
                    const exerciseName =
                      catalogExercise?.name ?? `Exercício #${item.position}`;
                    const itemStatus = getExecutedExerciseStatusMeta(
                      item.performed.status,
                    );

                    return (
                      <li
                        key={item.id}
                        className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"
                      >
                        <div className="flex flex-wrap items-start justify-between gap-2">
                          <div className="flex items-start gap-3">
                            <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-900 text-sm font-bold text-white">
                              {item.position}
                            </span>
                            <div>
                              <h3 className="text-base font-semibold text-slate-900">
                                {exerciseName}
                              </h3>
                              <p className="mt-0.5 text-xs text-slate-500">
                                {item.origin === 'PRESCRIBED'
                                  ? 'Prescrito'
                                  : 'Extra'}
                              </p>
                            </div>
                          </div>
                          <span
                            className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ${itemStatus.badgeClassName}`}
                          >
                            {itemStatus.label}
                          </span>
                        </div>

                        {item.prescribed && (
                          <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
                            <div className="rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Séries previstas
                              </dt>
                              <dd className="mt-0.5 text-sm font-semibold text-slate-900">
                                {item.prescribed.sets}
                              </dd>
                            </div>
                            <div className="rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Repetições
                              </dt>
                              <dd className="mt-0.5 text-sm font-semibold text-slate-900">
                                {item.prescribed.reps}
                              </dd>
                            </div>
                            <div className="rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Carga sugerida
                              </dt>
                              <dd className="mt-0.5 text-sm font-semibold text-slate-900">
                                {formatSuggestedLoadKg(item.prescribed.loadKg)}
                              </dd>
                            </div>
                            <div className="rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Descanso
                              </dt>
                              <dd className="mt-0.5 text-sm font-semibold text-slate-900">
                                {formatRestSeconds(item.prescribed.restSeconds)}
                              </dd>
                            </div>
                          </dl>
                        )}

                        <ExerciseVideoEmbed
                          exerciseName={exerciseName}
                          videoUrl={catalogExercise?.videoUrl}
                          elementId={`session-video-${item.id}`}
                        />
                      </li>
                    );
                  })}
                </ol>
              )}
            </section>
          </>
        )}
      </main>
    </div>
  );
}
