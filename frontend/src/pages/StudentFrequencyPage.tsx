import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import {
  buildStudentSessionRoute,
  getMembershipsForRole,
  ROUTES,
} from '../auth/authorization.ts';
import {
  fetchWorkoutFrequency,
  fetchWorkoutSessionHistory,
} from '../student/api.ts';
import { formatLocalDate, formatWeeklyAverage } from '../student/format.ts';
import type {
  WorkoutFrequencyResponse,
  WorkoutSessionHistoryItemResponse,
} from '../student/types.ts';

type WindowDays = 30 | 60 | 90;

const WINDOW_OPTIONS: readonly WindowDays[] = [30, 60, 90];
const WEEKDAY_LABELS = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'] as const;
const MAX_CALENDAR_SESSIONS = 100;

const monthFormatter = new Intl.DateTimeFormat('pt-BR', {
  month: 'long',
  year: 'numeric',
  timeZone: 'UTC',
});

interface CalendarMonth {
  year: number;
  monthIndex: number; // 0..11 (UTC)
}

interface FrequencyViewState {
  academyId: string;
  windowDays: WindowDays;
  frequency: WorkoutFrequencyResponse | null;
  completedSessions: WorkoutSessionHistoryItemResponse[];
  totalCompletedInRange: number;
  error: string | null;
}

function getCurrentUtcMonth(): CalendarMonth {
  const now = new Date();
  return { year: now.getUTCFullYear(), monthIndex: now.getUTCMonth() };
}

function shiftMonth(month: CalendarMonth, delta: number): CalendarMonth {
  const date = new Date(Date.UTC(month.year, month.monthIndex + delta, 1));
  return { year: date.getUTCFullYear(), monthIndex: date.getUTCMonth() };
}

function formatMonthLabel(month: CalendarMonth): string {
  const label = monthFormatter.format(
    new Date(Date.UTC(month.year, month.monthIndex, 1)),
  );
  return label.charAt(0).toUpperCase() + label.slice(1);
}

function computeUtcWindow(windowDays: WindowDays): { from: string; to: string } {
  const now = new Date();
  const to = new Date(
    Date.UTC(
      now.getUTCFullYear(),
      now.getUTCMonth(),
      now.getUTCDate(),
      23,
      59,
      59,
      999,
    ),
  );
  const from = new Date(
    Date.UTC(
      now.getUTCFullYear(),
      now.getUTCMonth(),
      now.getUTCDate() - (windowDays - 1),
      0,
      0,
      0,
      0,
    ),
  );
  return { from: from.toISOString(), to: to.toISOString() };
}

function toUtcDateKey(isoInstant: string): string | null {
  const date = new Date(isoInstant);
  if (Number.isNaN(date.getTime())) {
    return null;
  }
  return date.toISOString().slice(0, 10);
}

function formatDayKey(year: number, monthIndex: number, day: number): string {
  const m = String(monthIndex + 1).padStart(2, '0');
  const d = String(day).padStart(2, '0');
  return `${year}-${m}-${d}`;
}

/** Calendário mensal e detalhamento semanal de frequência real do aluno (ALP-09). */
export function StudentFrequencyPage() {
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

  const [windowDays, setWindowDays] = useState<WindowDays>(30);
  const [visibleMonth, setVisibleMonth] = useState<CalendarMonth>(() =>
    getCurrentUtcMonth(),
  );
  const [reloadKey, setReloadKey] = useState(0);
  const [viewState, setViewState] = useState<FrequencyViewState | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  function handleAcademyChange(nextAcademyId: string) {
    setWindowDays(30);
    setVisibleMonth(getCurrentUtcMonth());
    selectAcademy(nextAcademyId);
  }

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    const { from, to } = computeUtcWindow(windowDays);
    setIsLoading(true);

    Promise.all([
      fetchWorkoutFrequency(
        { accessToken, academyId: activeAcademyId, signal: controller.signal },
        { from, to },
      ),
      fetchWorkoutSessionHistory(
        { accessToken, academyId: activeAcademyId, signal: controller.signal },
        {
          status: 'COMPLETED',
          from,
          to,
          page: 0,
          size: MAX_CALENDAR_SESSIONS,
        },
      ),
    ])
      .then(([frequency, history]) => {
        if (controller.signal.aborted) {
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          windowDays,
          frequency,
          completedSessions: history.items,
          totalCompletedInRange: history.totalElements,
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
          windowDays,
          frequency: null,
          completedSessions: [],
          totalCompletedInRange: 0,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar sua frequência.',
        });
        setIsLoading(false);
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, windowDays, reloadKey, clearSession, navigate]);

  function handleRetry() {
    setViewState(null);
    setReloadKey((current) => current + 1);
  }

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  const currentView =
    viewState &&
    viewState.academyId === activeAcademyId &&
    viewState.windowDays === windowDays
      ? viewState
      : null;

  const sessionsByDay = useMemo(() => {
    const grouped = new Map<string, WorkoutSessionHistoryItemResponse[]>();
    for (const session of currentView?.completedSessions ?? []) {
      const key = toUtcDateKey(session.startedAt);
      if (!key) {
        continue;
      }
      const list = grouped.get(key) ?? [];
      list.push(session);
      grouped.set(key, list);
    }
    return grouped;
  }, [currentView]);

  const calendarCells = useMemo(() => {
    const firstWeekday = new Date(
      Date.UTC(visibleMonth.year, visibleMonth.monthIndex, 1),
    ).getUTCDay();
    const daysInMonth = new Date(
      Date.UTC(visibleMonth.year, visibleMonth.monthIndex + 1, 0),
    ).getUTCDate();
    const blanks = Array.from({ length: firstWeekday }, (_, i) => ({
      kind: 'blank' as const,
      key: `blank-${i}`,
    }));
    const days = Array.from({ length: daysInMonth }, (_, i) => {
      const dayNumber = i + 1;
      const dateKey = formatDayKey(
        visibleMonth.year,
        visibleMonth.monthIndex,
        dayNumber,
      );
      return {
        kind: 'day' as const,
        key: dateKey,
        dayNumber,
        sessions: sessionsByDay.get(dateKey) ?? [],
      };
    });
    return [...blanks, ...days];
  }, [visibleMonth, sessionsByDay]);

  const frequency = currentView?.frequency ?? null;
  const maxWeeklySessions = useMemo(() => {
    const counts = (frequency?.weeklyBreakdown ?? []).map(
      (item) => item.completedSessions,
    );
    return Math.max(1, ...counts);
  }, [frequency]);

  const isCalendarTruncated =
    (currentView?.totalCompletedInRange ?? 0) >
    (currentView?.completedSessions.length ?? 0);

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
              Calendário e frequência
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
        <div
          role="group"
          aria-label="Período de análise"
          className="flex flex-wrap items-center gap-2"
        >
          {WINDOW_OPTIONS.map((days) => (
            <button
              key={days}
              type="button"
              aria-pressed={windowDays === days}
              onClick={() => setWindowDays(days)}
              className={`min-h-11 rounded-lg px-3.5 py-2 text-xs font-semibold transition focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 ${
                windowDays === days
                  ? 'bg-slate-900 text-white'
                  : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-100'
              }`}
            >
              Últimos {days} dias
            </button>
          ))}
        </div>

        {isLoading && !currentView && (
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando calendário e frequência...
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

        {frequency && !currentView?.error && (
          <>
            <section
              aria-label="Indicadores de frequência"
              className="grid grid-cols-2 gap-3 lg:grid-cols-4 lg:gap-4"
            >
              <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                <p className="text-xs font-medium text-slate-500">
                  Sessões concluídas
                </p>
                <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                  {frequency.totalCompletedSessions}
                </p>
              </div>
              <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                <p className="text-xs font-medium text-slate-500">
                  Dias treinados
                </p>
                <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                  {frequency.distinctTrainingDays}
                </p>
              </div>
              <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                <p className="text-xs font-medium text-slate-500">
                  Média semanal
                </p>
                <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                  {formatWeeklyAverage(frequency.averageSessionsPerWeek)}
                </p>
              </div>
              <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                <p className="text-xs font-medium text-slate-500">
                  Sequência atual
                </p>
                <p className="mt-2 text-xl font-bold text-slate-900 sm:text-2xl">
                  {frequency.currentStreakDays}{' '}
                  {frequency.currentStreakDays === 1 ? 'dia' : 'dias'}
                </p>
              </div>
            </section>

            <section
              aria-labelledby="calendar-heading"
              className="min-w-0 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6"
            >
              <div className="flex flex-wrap items-center justify-between gap-3">
                <h2
                  id="calendar-heading"
                  className="text-lg font-semibold text-slate-900"
                >
                  {formatMonthLabel(visibleMonth)}
                </h2>
                <div className="flex w-full items-center gap-2 sm:w-auto">
                  <button
                    type="button"
                    onClick={() =>
                      setVisibleMonth((prev) => shiftMonth(prev, -1))
                    }
                    className="min-h-11 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 sm:min-h-0 sm:flex-none sm:py-1.5"
                  >
                    ← Mês anterior
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      setVisibleMonth((prev) => shiftMonth(prev, 1))
                    }
                    className="min-h-11 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 sm:min-h-0 sm:flex-none sm:py-1.5"
                  >
                    Próximo mês →
                  </button>
                </div>
              </div>

              <div className="mt-4 grid grid-cols-7 gap-0.5 text-center text-[10px] font-semibold text-slate-500 uppercase sm:gap-1 sm:text-[11px]">
                {WEEKDAY_LABELS.map((label) => (
                  <div key={label} className="py-1">
                    {label}
                  </div>
                ))}
              </div>

              <div className="mt-1 grid grid-cols-7 gap-0.5 sm:gap-1.5">
                {calendarCells.map((cell) => {
                  if (cell.kind === 'blank') {
                    return <div key={cell.key} aria-hidden="true" />;
                  }
                  const count = cell.sessions.length;
                  if (count === 0) {
                    return (
                      <div
                        key={cell.key}
                        className="flex min-h-11 min-w-0 flex-col items-center justify-center rounded-lg border border-slate-100 bg-slate-50 px-0.5 py-1 text-xs text-slate-500"
                      >
                        {cell.dayNumber}
                      </div>
                    );
                  }
                  const target =
                    count === 1
                      ? buildStudentSessionRoute(cell.sessions[0].id)
                      : ROUTES.studentHistory;
                  const ariaLabel = `${formatLocalDate(cell.key)}: ${count} ${count === 1 ? 'treino concluído' : 'treinos concluídos'}`;
                  return (
                    <Link
                      key={cell.key}
                      to={target}
                      aria-label={ariaLabel}
                      title={ariaLabel}
                      className="flex min-h-11 min-w-0 flex-col items-center justify-center rounded-lg border border-emerald-300 bg-emerald-50 px-0.5 py-1 text-xs font-bold text-emerald-900 transition hover:bg-emerald-100 focus:ring-2 focus:ring-emerald-600/30 focus:outline-none"
                    >
                      <span>{cell.dayNumber}</span>
                      {count > 1 && (
                        <span className="text-[10px] font-semibold text-emerald-700">
                          {count}x
                        </span>
                      )}
                    </Link>
                  );
                })}
              </div>

              <div className="mt-4 flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500">
                <p>
                  Dias em verde indicam treinos concluídos (UTC) na janela
                  selecionada de {windowDays} dias.
                </p>
                {isCalendarTruncated && (
                  <p className="font-medium text-amber-800">
                    Exibindo as {currentView?.completedSessions.length} sessões
                    mais recentes do período.
                  </p>
                )}
              </div>
            </section>

            <section
              aria-labelledby="weekly-heading"
              className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
            >
              <h2
                id="weekly-heading"
                className="text-lg font-semibold text-slate-900"
              >
                Resumo semanal
              </h2>

              {frequency.totalCompletedSessions === 0 ||
              frequency.weeklyBreakdown.length === 0 ? (
                <p className="mt-3 text-sm text-slate-600">
                  Nenhuma sessão concluída neste período ainda.
                </p>
              ) : (
                <ul className="mt-4 space-y-3">
                  {frequency.weeklyBreakdown.map((item) => {
                    const widthPercent = Math.round(
                      (item.completedSessions / maxWeeklySessions) * 100,
                    );
                    return (
                      <li key={item.week} className="space-y-1">
                        <div className="flex flex-wrap items-center justify-between gap-x-2 gap-y-0.5 text-xs">
                          <span className="font-semibold text-slate-800">
                            Semana de {formatLocalDate(item.weekStartDate)}
                          </span>
                          <span className="text-slate-600">
                            {item.completedSessions}{' '}
                            {item.completedSessions === 1
                              ? 'sessão'
                              : 'sessões'}{' '}
                            · {item.distinctTrainingDays}{' '}
                            {item.distinctTrainingDays === 1 ? 'dia' : 'dias'}
                          </span>
                        </div>
                        <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
                          <div
                            className="h-full rounded-full bg-slate-900 transition-all"
                            style={{ width: `${widthPercent}%` }}
                          />
                        </div>
                      </li>
                    );
                  })}
                </ul>
              )}
            </section>
          </>
        )}
      </main>
    </div>
  );
}
