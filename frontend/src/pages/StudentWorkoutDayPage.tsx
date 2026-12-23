import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { ExerciseVideoEmbed } from '../components/ExerciseVideoEmbed.tsx';
import { StartSessionAlert } from '../components/StartSessionAlert.tsx';
import { StudentBottomNav } from '../components/StudentBottomNav.tsx';
import {
  fetchCurrentWorkoutPlanDayExercises,
  fetchCurrentWorkoutPlanDays,
} from '../student/api.ts';
import {
  formatEquipment,
  formatMuscleGroup,
  formatRestSeconds,
  formatSuggestedLoadKg,
} from '../student/format.ts';
import type {
  PrescribedExerciseResponse,
  StudentWorkoutDayResponse,
} from '../student/types.ts';
import { useStartWorkoutSession } from '../student/useStartWorkoutSession.ts';

interface DayViewState {
  academyId: string;
  workoutDayId: string;
  day: StudentWorkoutDayResponse | null;
  exercises: PrescribedExerciseResponse[];
  notFound: boolean;
  error: string | null;
}

/** Exibe os exercícios prescritos e vídeo demonstrativo opcional de uma divisão da ficha atual do aluno (ALP-03, ALP-04). */
export function StudentWorkoutDayPage() {
  const { workoutDayId } = useParams<{ workoutDayId: string }>();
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

  const [viewState, setViewState] = useState<DayViewState | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [reloadKey, setReloadKey] = useState(0);
  const startSession = useStartWorkoutSession(activeAcademyId);

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId || !workoutDayId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);

    Promise.all([
      fetchCurrentWorkoutPlanDayExercises(
        { accessToken, academyId: activeAcademyId, signal: controller.signal },
        workoutDayId,
      ),
      fetchCurrentWorkoutPlanDays({
        accessToken,
        academyId: activeAcademyId,
        signal: controller.signal,
      }).catch((error: unknown) => {
        if (error instanceof ApiError && error.status === 401) {
          throw error;
        }
        if (isAbortError(error)) {
          throw error;
        }
        return null;
      }),
    ])
      .then(([exercises, days]) => {
        if (controller.signal.aborted) {
          return;
        }
        const matchedDay =
          days?.find((item) => item.id === workoutDayId) ?? null;
        setViewState({
          academyId: activeAcademyId,
          workoutDayId,
          day: matchedDay,
          exercises,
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
            workoutDayId,
            day: null,
            exercises: [],
            notFound: true,
            error: null,
          });
          setIsLoading(false);
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          workoutDayId,
          day: null,
          exercises: [],
          notFound: false,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar os exercícios deste treino.',
        });
        setIsLoading(false);
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, workoutDayId, reloadKey, clearSession, navigate]);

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
    viewState.workoutDayId === workoutDayId
      ? viewState
      : null;

  const headingTitle = currentView?.day
    ? `Treino ${currentView.day.divisionCode} — ${currentView.day.title}`
    : 'Exercícios do treino';

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-col gap-3 px-4 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-4 sm:px-6 sm:py-5">
          <div className="min-w-0">
            <Link
              to={ROUTES.studentWorkoutPlan}
              className="inline-flex min-h-11 items-center text-xs font-semibold tracking-wide text-slate-500 uppercase hover:text-slate-900 sm:min-h-0"
            >
              ← Voltar para ficha
            </Link>
            <h1 className="mt-0.5 break-words text-xl font-bold tracking-tight text-slate-900 sm:mt-1 sm:text-2xl">
              {headingTitle}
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
            Carregando exercícios do treino...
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
              Treino não encontrado na ficha atual
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Esta divisão não está disponível na sua ficha liberada vigente
              para a academia selecionada.
            </p>
            <Link
              to={ROUTES.studentWorkoutPlan}
              className="mt-5 inline-flex min-h-11 items-center rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800 sm:min-h-0"
            >
              Voltar para ficha
            </Link>
          </section>
        )}

        {currentView && !currentView.error && !currentView.notFound && (
          <>
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <p className="text-sm text-slate-600">
                Pronto para começar? Uma nova sessão copiará a prescrição atual
                como referência.
              </p>
              <button
                type="button"
                disabled={startSession.startingKey !== null || !workoutDayId}
                onClick={() =>
                  workoutDayId && void startSession.start(workoutDayId)
                }
                className="min-h-11 w-full shrink-0 rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60 sm:min-h-0 sm:w-auto sm:py-2"
              >
                {startSession.startingKey === workoutDayId
                  ? 'Iniciando...'
                  : 'Iniciar treino'}
              </button>
            </div>

            {currentView.day?.notes && (
              <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
                <p className="text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  Orientações do treino
                </p>
                <p className="mt-1.5 text-sm whitespace-pre-line text-slate-700">
                  {currentView.day.notes}
                </p>
              </section>
            )}

            {currentView.exercises.length === 0 ? (
              <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-600 shadow-sm">
                Nenhum exercício prescrito nesta divisão ainda.
              </div>
            ) : (
              <ol className="space-y-4">
                {currentView.exercises.map((item) => {
                  const muscleLabel = formatMuscleGroup(
                    item.exercise.muscleGroup,
                  );
                  const equipmentLabel = formatEquipment(
                    item.exercise.equipment,
                  );
                  const meta = [muscleLabel, equipmentLabel]
                    .filter(Boolean)
                    .join(' · ');

                  return (
                    <li
                      key={item.id}
                      className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"
                    >
                      <div className="flex flex-wrap items-start justify-between gap-3">
                        <div className="flex min-w-0 items-start gap-3">
                          <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-900 text-sm font-bold text-white">
                            {item.position}
                          </span>
                          <div className="min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              <h2 className="break-words text-base font-semibold text-slate-900">
                                {item.exercise.name}
                              </h2>
                              {!item.exercise.active && (
                                <span className="inline-flex rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600 ring-1 ring-slate-200">
                                  Inativo no catálogo
                                </span>
                              )}
                            </div>
                            {meta && (
                              <p className="mt-0.5 text-xs text-slate-500">
                                {meta}
                              </p>
                            )}
                          </div>
                        </div>
                      </div>

                      <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
                        <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                          <dt className="text-xs font-medium text-slate-500">
                            Séries
                          </dt>
                          <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
                            {item.sets}
                          </dd>
                        </div>
                        <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                          <dt className="text-xs font-medium text-slate-500">
                            Repetições
                          </dt>
                          <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
                            {item.reps}
                          </dd>
                        </div>
                        <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                          <dt className="text-xs font-medium text-slate-500">
                            Carga sugerida
                          </dt>
                          <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
                            {formatSuggestedLoadKg(item.suggestedLoadKg)}
                          </dd>
                        </div>
                        <div className="min-w-0 rounded-xl bg-slate-50 p-3">
                          <dt className="text-xs font-medium text-slate-500">
                            Descanso
                          </dt>
                          <dd className="mt-0.5 break-words text-sm font-semibold text-slate-900">
                            {formatRestSeconds(item.restSeconds)}
                          </dd>
                        </div>
                      </dl>

                      {item.notes && (
                        <div className="mt-3 break-words rounded-xl border border-slate-100 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-700">
                          <span className="font-semibold text-slate-800">
                            Observações:{' '}
                          </span>
                          <span className="whitespace-pre-line">
                            {item.notes}
                          </span>
                        </div>
                      )}

                      <ExerciseVideoEmbed
                        exerciseName={item.exercise.name}
                        videoUrl={item.exercise.videoUrl}
                        elementId={`exercise-video-${item.id}`}
                      />
                    </li>
                  );
                })}
              </ol>
            )}
          </>
        )}
      </main>

      <StudentBottomNav />
    </div>
  );
}
