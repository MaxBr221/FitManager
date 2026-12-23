import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { ExerciseSetsEditor } from '../components/ExerciseSetsEditor.tsx';
import { ExerciseVideoEmbed } from '../components/ExerciseVideoEmbed.tsx';
import { StudentBottomNav } from '../components/StudentBottomNav.tsx';
import {
  addExecutedSet,
  cancelWorkoutSession,
  completeWorkoutSession,
  deleteExecutedSet,
  fetchCurrentWorkoutPlanDayExercises,
  fetchWorkoutSessionById,
  updateExecutedExercise,
  updateExecutedSet,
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
  ExecutedExerciseStatus,
  ExerciseSummary,
  SaveExecutedSetPayload,
  WorkoutSessionDetailResponse,
} from '../student/types.ts';

const MAX_SESSION_NOTES_LENGTH = 500;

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
  const [busyExerciseId, setBusyExerciseId] = useState<string | null>(null);
  const [isClosingSession, setIsClosingSession] = useState(false);
  const [confirmCloseAction, setConfirmCloseAction] = useState<
    'complete' | 'cancel' | null
  >(null);
  const [closingNotes, setClosingNotes] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);
  const [refreshError, setRefreshError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const mutationControllerRef = useRef<AbortController | null>(null);
  const contextVersionRef = useRef(0);

  useEffect(() => {
    contextVersionRef.current += 1;
    mutationControllerRef.current?.abort();
    mutationControllerRef.current = null;
    setBusyExerciseId(null);
    setIsClosingSession(false);
    setConfirmCloseAction(null);
    setClosingNotes('');
    setActionError(null);
    setRefreshError(null);
    return () => {
      contextVersionRef.current += 1;
      mutationControllerRef.current?.abort();
      mutationControllerRef.current = null;
    };
  }, [activeAcademyId, sessionId]);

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
    setActionError(null);
    setRefreshError(null);
    setViewState(null);
    setReloadKey((current) => current + 1);
  }

  async function handleUpdateExerciseStatus(
    executedExerciseId: string,
    nextStatus: ExecutedExerciseStatus,
  ) {
    if (!accessToken || !activeAcademyId || !sessionId || isClosingSession) {
      return;
    }
    setActionError(null);
    try {
      await runSetMutation(executedExerciseId, (signal) =>
        updateExecutedExercise(
          { accessToken, academyId: activeAcademyId, signal },
          sessionId,
          executedExerciseId,
          { status: nextStatus },
        ),
      );
    } catch (error: unknown) {
      setActionError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível atualizar o status do exercício.',
      );
    }
  }

  async function handleCloseSession(action: 'complete' | 'cancel') {
    if (
      !accessToken ||
      !activeAcademyId ||
      !sessionId ||
      isClosingSession ||
      busyExerciseId !== null
    ) {
      return;
    }
    const trimmedNotes = closingNotes.trim();
    if (trimmedNotes.length > MAX_SESSION_NOTES_LENGTH) {
      setActionError(
        `Observações da sessão devem ter no máximo ${MAX_SESSION_NOTES_LENGTH} caracteres.`,
      );
      return;
    }

    mutationControllerRef.current?.abort();
    const controller = new AbortController();
    mutationControllerRef.current = controller;
    const version = contextVersionRef.current;

    setIsClosingSession(true);
    setActionError(null);
    setRefreshError(null);
    try {
      const payload = trimmedNotes ? { notes: trimmedNotes } : {};
      const updated =
        action === 'complete'
          ? await completeWorkoutSession(
              { accessToken, academyId: activeAcademyId, signal: controller.signal },
              sessionId,
              payload,
            )
          : await cancelWorkoutSession(
              { accessToken, academyId: activeAcademyId, signal: controller.signal },
              sessionId,
              payload,
            );
      if (controller.signal.aborted || contextVersionRef.current !== version) {
        return;
      }
      setConfirmCloseAction(null);
      setClosingNotes('');
      setViewState((prev) =>
        prev &&
        prev.academyId === activeAcademyId &&
        prev.sessionId === sessionId
          ? { ...prev, session: updated }
          : prev,
      );
    } catch (error: unknown) {
      if (
        controller.signal.aborted ||
        contextVersionRef.current !== version ||
        isAbortError(error)
      ) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      setActionError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível encerrar a sessão.',
      );
    } finally {
      if (
        contextVersionRef.current === version &&
        mutationControllerRef.current === controller
      ) {
        mutationControllerRef.current = null;
        setIsClosingSession(false);
      }
    }
  }

  async function runSetMutation(
    executedExerciseId: string,
    operation: (signal: AbortSignal) => Promise<unknown>,
  ) {
    if (!accessToken || !activeAcademyId || !sessionId) {
      return;
    }
    mutationControllerRef.current?.abort();
    const controller = new AbortController();
    mutationControllerRef.current = controller;
    const version = contextVersionRef.current;

    setBusyExerciseId(executedExerciseId);
    setRefreshError(null);
    try {
      await operation(controller.signal);
    } catch (error: unknown) {
      if (
        controller.signal.aborted ||
        contextVersionRef.current !== version ||
        isAbortError(error)
      ) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      throw error;
    }

    if (controller.signal.aborted || contextVersionRef.current !== version) {
      return;
    }

    try {
      const updated = await fetchWorkoutSessionById(
        { accessToken, academyId: activeAcademyId, signal: controller.signal },
        sessionId,
      );
      if (controller.signal.aborted || contextVersionRef.current !== version) {
        return;
      }
      setViewState((prev) =>
        prev &&
        prev.academyId === activeAcademyId &&
        prev.sessionId === sessionId
          ? { ...prev, session: updated }
          : prev,
      );
    } catch (error: unknown) {
      if (
        controller.signal.aborted ||
        contextVersionRef.current !== version ||
        isAbortError(error)
      ) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      // A mutação já foi persistida; alerta separado evita novo POST duplicado no formulário.
      setRefreshError(
        'Alteração salva, mas não foi possível atualizar os totais agora.',
      );
    } finally {
      if (
        contextVersionRef.current === version &&
        mutationControllerRef.current === controller
      ) {
        mutationControllerRef.current = null;
        setBusyExerciseId(null);
      }
    }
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
        <div className="mx-auto flex max-w-5xl flex-col gap-3 px-4 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-4 sm:px-6 sm:py-5">
          <div className="min-w-0">
            <Link
              to={ROUTES.student}
              className="inline-flex min-h-11 items-center text-xs font-semibold tracking-wide text-slate-500 uppercase hover:text-slate-900 sm:min-h-0"
            >
              ← Voltar ao painel
            </Link>
            <div className="mt-0.5 flex flex-wrap items-center gap-2 sm:mt-1">
              <h1 className="break-words text-xl font-bold tracking-tight text-slate-900 sm:text-2xl">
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
        {refreshError && (
          <div
            role="alert"
            className="flex flex-col items-start gap-2 rounded-2xl border border-amber-300 bg-amber-50 p-4 text-sm text-amber-950 sm:flex-row sm:items-center sm:justify-between"
          >
            <span>{refreshError}</span>
            <button
              type="button"
              onClick={handleRetry}
              className="min-h-11 shrink-0 rounded-lg border border-amber-300 bg-white px-3.5 py-2 text-xs font-semibold text-amber-900 hover:bg-amber-100 sm:min-h-0 sm:px-3 sm:py-1.5"
            >
              Atualizar sessão
            </button>
          </div>
        )}

        {actionError && (
          <div
            role="alert"
            className="flex flex-col items-start gap-2 rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-700 sm:flex-row sm:items-center sm:justify-between"
          >
            <span>{actionError}</span>
            <button
              type="button"
              onClick={() => setActionError(null)}
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3 py-2 text-xs font-semibold text-red-700 hover:bg-red-100 sm:min-h-0 sm:px-2.5 sm:py-1"
            >
              Fechar
            </button>
          </div>
        )}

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
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 transition hover:bg-red-100 focus:ring-2 focus:ring-red-400/40 focus:outline-none sm:min-h-0 sm:px-3 sm:py-1.5"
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
              className="mt-5 inline-flex min-h-11 items-center rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800 sm:min-h-0"
            >
              Voltar ao painel
            </Link>
          </section>
        )}

        {session && (
          <>
            <section className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm font-medium text-slate-600">
                  <p>
                    Iniciada em{' '}
                    <span className="font-semibold text-slate-900">
                      {formatDateTime(session.startedAt)}
                    </span>
                  </p>
                  {session.completedAt && (
                    <p>
                      Concluída em{' '}
                      <span className="font-semibold text-emerald-700">
                        {formatDateTime(session.completedAt)}
                      </span>
                    </p>
                  )}
                  {session.cancelledAt && (
                    <p>
                      Cancelada em{' '}
                      <span className="font-semibold text-slate-700">
                        {formatDateTime(session.cancelledAt)}
                      </span>
                    </p>
                  )}
                </div>
                {session.workoutDayId === null && (
                  <span className="inline-flex rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700 ring-1 ring-slate-200">
                    Sessão avulsa
                  </span>
                )}
              </div>

              {session.notes && (
                <p className="mt-3 break-words rounded-xl bg-slate-50 p-3 text-sm whitespace-pre-line text-slate-700">
                  {session.notes}
                </p>
              )}

              <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
                <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Exercícios prescritos
                  </dt>
                  <dd className="mt-0.5 text-lg font-bold text-slate-900">
                    {session.summary.completedPrescribedExercisesCount}/
                    {session.summary.prescribedExercisesCount}
                  </dd>
                </div>
                <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Exercícios extras
                  </dt>
                  <dd className="mt-0.5 text-lg font-bold text-slate-900">
                    {session.summary.extraExercisesCount}
                  </dd>
                </div>
                <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Séries concluídas
                  </dt>
                  <dd className="mt-0.5 text-lg font-bold text-slate-900">
                    {session.summary.completedSetsCount}
                  </dd>
                </div>
                <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                  <dt className="text-xs font-medium text-slate-500">
                    Volume total
                  </dt>
                  <dd className="mt-0.5 break-words text-lg font-bold text-slate-900">
                    {formatVolumeKg(session.summary.totalVolumeKg)}
                  </dd>
                </div>
              </dl>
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
                          <div className="flex min-w-0 items-start gap-3">
                            <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-900 text-sm font-bold text-white">
                              {item.position}
                            </span>
                            <div className="min-w-0">
                              <h3 className="break-words text-base font-semibold text-slate-900">
                                {exerciseName}
                              </h3>
                              <p className="mt-0.5 text-xs text-slate-500">
                                {item.origin === 'PRESCRIBED'
                                  ? 'Prescrito'
                                  : 'Extra'}
                              </p>
                            </div>
                          </div>
                          <div className="flex w-full flex-wrap items-center gap-2 sm:w-auto">
                            <span
                              className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ${itemStatus.badgeClassName}`}
                            >
                              {itemStatus.label}
                            </span>
                            {session.status === 'IN_PROGRESS' && (
                              <div className="flex flex-wrap items-center gap-1.5">
                                {item.performed.status !== 'COMPLETED' && (
                                  <button
                                    type="button"
                                    disabled={
                                      busyExerciseId !== null ||
                                      isClosingSession
                                    }
                                    onClick={() =>
                                      void handleUpdateExerciseStatus(
                                        item.id,
                                        'COMPLETED',
                                      )
                                    }
                                    className="min-h-11 rounded-md border border-emerald-300 bg-emerald-50 px-3 py-1.5 text-xs font-semibold text-emerald-800 transition hover:bg-emerald-100 disabled:opacity-60 sm:min-h-0 sm:px-2.5 sm:py-1"
                                  >
                                    Concluir exercício
                                  </button>
                                )}
                                {item.performed.status !== 'SKIPPED' && (
                                  <button
                                    type="button"
                                    disabled={
                                      busyExerciseId !== null ||
                                      isClosingSession
                                    }
                                    onClick={() =>
                                      void handleUpdateExerciseStatus(
                                        item.id,
                                        'SKIPPED',
                                      )
                                    }
                                    className="min-h-11 rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-slate-100 disabled:opacity-60 sm:min-h-0 sm:px-2.5 sm:py-1"
                                  >
                                    Pular
                                  </button>
                                )}
                                {item.performed.status !== 'PENDING' && (
                                  <button
                                    type="button"
                                    disabled={
                                      busyExerciseId !== null ||
                                      isClosingSession
                                    }
                                    onClick={() =>
                                      void handleUpdateExerciseStatus(
                                        item.id,
                                        'PENDING',
                                      )
                                    }
                                    className="min-h-11 rounded-md border border-amber-300 bg-amber-50 px-3 py-1.5 text-xs font-medium text-amber-900 transition hover:bg-amber-100 disabled:opacity-60 sm:min-h-0 sm:px-2.5 sm:py-1"
                                  >
                                    Reabrir
                                  </button>
                                )}
                              </div>
                            )}
                          </div>
                        </div>

                        {item.prescribed && (
                          <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
                            <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Séries previstas
                              </dt>
                              <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
                                {item.prescribed.sets}
                              </dd>
                            </div>
                            <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Repetições
                              </dt>
                              <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
                                {item.prescribed.reps}
                              </dd>
                            </div>
                            <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Carga sugerida
                              </dt>
                              <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
                                {formatSuggestedLoadKg(item.prescribed.loadKg)}
                              </dd>
                            </div>
                            <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                              <dt className="text-xs font-medium text-slate-500">
                                Descanso
                              </dt>
                              <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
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

                        <ExerciseSetsEditor
                          exerciseId={item.id}
                          sets={item.sets}
                          editable={session.status === 'IN_PROGRESS'}
                          isBusy={busyExerciseId !== null || isClosingSession}
                          onAddSet={(payload: SaveExecutedSetPayload) =>
                            runSetMutation(item.id, (signal) =>
                              addExecutedSet(
                                {
                                  accessToken: accessToken!,
                                  academyId: activeAcademyId,
                                  signal,
                                },
                                session.id,
                                item.id,
                                payload,
                              ),
                            )
                          }
                          onUpdateSet={(
                            setId: string,
                            payload: SaveExecutedSetPayload,
                          ) =>
                            runSetMutation(item.id, (signal) =>
                              updateExecutedSet(
                                {
                                  accessToken: accessToken!,
                                  academyId: activeAcademyId,
                                  signal,
                                },
                                session.id,
                                item.id,
                                setId,
                                payload,
                              ),
                            )
                          }
                          onDeleteSet={(setId: string) =>
                            runSetMutation(item.id, (signal) =>
                              deleteExecutedSet(
                                {
                                  accessToken: accessToken!,
                                  academyId: activeAcademyId,
                                  signal,
                                },
                                session.id,
                                item.id,
                                setId,
                              ),
                            )
                          }
                        />
                      </li>
                    );
                  })}
                </ol>
              )}
            </section>

            {session.status === 'IN_PROGRESS' && (
              <section
                aria-labelledby="close-session-heading"
                className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
              >
                <h2
                  id="close-session-heading"
                  className="text-lg font-semibold text-slate-900"
                >
                  Encerrar sessão
                </h2>
                <p className="mt-1 text-sm text-slate-600">
                  Após finalizar ou cancelar, a sessão fica salva no seu
                  histórico e não poderá mais ser editada.
                </p>

                <label
                  htmlFor="closing-session-notes"
                  className="mt-4 block text-xs font-medium text-slate-600"
                >
                  Observações finais (opcional)
                  <textarea
                    id="closing-session-notes"
                    rows={2}
                    maxLength={MAX_SESSION_NOTES_LENGTH}
                    value={closingNotes}
                    onChange={(event) => setClosingNotes(event.target.value)}
                    disabled={isClosingSession}
                    placeholder="Como foi o treino hoje? (deixe em branco para manter as observações atuais)"
                    className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none disabled:bg-slate-100 sm:text-sm"
                  />
                </label>

                {confirmCloseAction ? (
                  <div className="mt-4 flex flex-col gap-3 rounded-xl border border-amber-300 bg-amber-50 p-4 sm:flex-row sm:items-center sm:justify-between">
                    <p className="text-sm text-amber-950">
                      {confirmCloseAction === 'complete'
                        ? 'Sessões finalizadas não podem mais ser editadas. Deseja finalizar agora?'
                        : 'Deseja cancelar esta sessão? O registro ficará salvo como cancelado.'}
                    </p>
                    <div className="flex w-full flex-wrap items-center gap-2 sm:w-auto">
                      <button
                        type="button"
                        disabled={isClosingSession || busyExerciseId !== null}
                        onClick={() => setConfirmCloseAction(null)}
                        className="min-h-11 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:opacity-60 sm:min-h-0 sm:flex-none sm:py-1.5"
                      >
                        Voltar
                      </button>
                      <button
                        type="button"
                        disabled={isClosingSession || busyExerciseId !== null}
                        onClick={() =>
                          void handleCloseSession(confirmCloseAction)
                        }
                        className={`min-h-11 flex-1 rounded-lg px-3.5 py-2 text-xs font-semibold text-white transition disabled:opacity-60 sm:min-h-0 sm:flex-none sm:py-1.5 ${
                          confirmCloseAction === 'complete'
                            ? 'bg-emerald-700 hover:bg-emerald-800'
                            : 'bg-red-700 hover:bg-red-800'
                        }`}
                      >
                        {isClosingSession
                          ? 'Salvando...'
                          : confirmCloseAction === 'complete'
                            ? 'Confirmar finalização'
                            : 'Confirmar cancelamento'}
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="mt-4 flex flex-col gap-2.5 sm:flex-row sm:flex-wrap sm:items-center sm:gap-3">
                    <button
                      type="button"
                      disabled={busyExerciseId !== null || isClosingSession}
                      onClick={() => {
                        setActionError(null);
                        setConfirmCloseAction('complete');
                      }}
                      className="min-h-11 w-full rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none disabled:opacity-60 sm:min-h-0 sm:w-auto sm:py-2"
                    >
                      Finalizar sessão
                    </button>
                    <button
                      type="button"
                      disabled={busyExerciseId !== null || isClosingSession}
                      onClick={() => {
                        setActionError(null);
                        setConfirmCloseAction('cancel');
                      }}
                      className="min-h-11 w-full rounded-lg border border-red-200 bg-white px-4 py-2.5 text-sm font-semibold text-red-700 transition hover:bg-red-50 focus:ring-2 focus:ring-red-400/30 focus:outline-none disabled:opacity-60 sm:min-h-0 sm:w-auto sm:py-2"
                    >
                      Cancelar sessão
                    </button>
                  </div>
                )}
              </section>
            )}
          </>
        )}
      </main>

      <StudentBottomNav />
    </div>
  );
}
