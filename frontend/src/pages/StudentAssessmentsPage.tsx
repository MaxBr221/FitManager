import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { AssessmentTrendChart } from '../components/AssessmentTrendChart.tsx';
import {
  fetchOwnAssessmentComparison,
  fetchOwnAssessments,
} from '../student/api.ts';
import { formatLocalDate } from '../student/format.ts';
import type {
  AssessmentComparisonResponse,
  BodyMeasurementsDeltaResponse,
  MetricDeltaResponse,
  StudentAssessmentPageResponse,
} from '../student/types.ts';

const PAGE_SIZE = 10;
const MAX_SERIES_POINTS = 100;

const MEASUREMENT_LABELS: Array<{
  key: keyof BodyMeasurementsDeltaResponse;
  label: string;
}> = [
  { key: 'neckCm', label: 'Pescoço' },
  { key: 'chestCm', label: 'Peitoral' },
  { key: 'waistCm', label: 'Cintura' },
  { key: 'abdomenCm', label: 'Abdômen' },
  { key: 'hipCm', label: 'Quadril' },
  { key: 'rightArmCm', label: 'Braço direito' },
  { key: 'leftArmCm', label: 'Braço esquerdo' },
  { key: 'rightThighCm', label: 'Coxa direita' },
  { key: 'leftThighCm', label: 'Coxa esquerda' },
  { key: 'rightCalfCm', label: 'Panturrilha direita' },
  { key: 'leftCalfCm', label: 'Panturrilha esquerda' },
];

const numFmt = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
});

function formatMetric(value: number | null, unit: string): string {
  if (value === null) {
    return '—';
  }
  const formatted = numFmt.format(value);
  return unit === '%' ? `${formatted}%` : `${formatted} ${unit}`;
}

function formatDeltaText(metric: MetricDeltaResponse | null, unit: string): string {
  if (!metric || metric.delta === null) {
    return 'Sem comparação';
  }
  const sign = metric.delta > 0 ? '+' : '';
  const unitFormatted = formatMetric(metric.delta, unit);
  const pct =
    metric.percentChange === null
      ? ''
      : ` (${metric.percentChange > 0 ? '+' : ''}${numFmt.format(metric.percentChange)}%)`;
  return `${sign}${unitFormatted}${pct}`;
}

interface ComparisonSectionState {
  academyId: string;
  data: AssessmentComparisonResponse | null;
  error: string | null;
}

interface HistorySectionState {
  academyId: string;
  data: StudentAssessmentPageResponse | null;
  error: string | null;
}

/** Comparativo de avaliações físicas, gráficos SVG leves e histórico do aluno (AVA-05). */
export function StudentAssessmentsPage() {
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

  const [baseId, setBaseId] = useState<string>('');
  const [targetId, setTargetId] = useState<string>('');
  const [page, setPage] = useState(0);
  const [comparisonReloadKey, setComparisonReloadKey] = useState(0);
  const [historyReloadKey, setHistoryReloadKey] = useState(0);
  const [comparisonState, setComparisonState] =
    useState<ComparisonSectionState | null>(null);
  const [historyState, setHistoryState] =
    useState<HistorySectionState | null>(null);
  const [isLoadingComparison, setIsLoadingComparison] = useState(true);
  const [isLoadingHistory, setIsLoadingHistory] = useState(true);

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  useEffect(() => {
    setBaseId('');
    setTargetId('');
    setPage(0);
  }, [activeAcademyId]);

  function handleAcademyChange(nextAcademyId: string) {
    setBaseId('');
    setTargetId('');
    setPage(0);
    selectAcademy(nextAcademyId);
  }

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoadingComparison(false);
      return;
    }

    const controller = new AbortController();
    setIsLoadingComparison(true);
    const hasCustomPair = Boolean(baseId && targetId);

    fetchOwnAssessmentComparison(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      hasCustomPair ? { baseId, targetId } : {},
    )
      .then((data) => {
        if (controller.signal.aborted) {
          return;
        }
        setComparisonState({ academyId: activeAcademyId, data, error: null });
        setIsLoadingComparison(false);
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
        setComparisonState({
          academyId: activeAcademyId,
          data: null,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar o comparativo de avaliações.',
        });
        setIsLoadingComparison(false);
      });

    return () => {
      controller.abort();
    };
  }, [
    accessToken,
    activeAcademyId,
    baseId,
    targetId,
    comparisonReloadKey,
    clearSession,
    navigate,
  ]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoadingHistory(false);
      return;
    }

    const controller = new AbortController();
    setIsLoadingHistory(true);

    fetchOwnAssessments(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      { page, size: PAGE_SIZE },
    )
      .then((data) => {
        if (controller.signal.aborted) {
          return;
        }
        setHistoryState({ academyId: activeAcademyId, data, error: null });
        setIsLoadingHistory(false);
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
        setHistoryState({
          academyId: activeAcademyId,
          data: null,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar o histórico de avaliações.',
        });
        setIsLoadingHistory(false);
      });

    return () => {
      controller.abort();
    };
  }, [
    accessToken,
    activeAcademyId,
    page,
    historyReloadKey,
    clearSession,
    navigate,
  ]);

  function handleRetryComparison() {
    setComparisonState(null);
    setComparisonReloadKey((current) => current + 1);
  }

  function handleRetryHistory() {
    setHistoryState(null);
    setHistoryReloadKey((current) => current + 1);
  }

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  const currentComparison =
    comparisonState && comparisonState.academyId === activeAcademyId
      ? comparisonState
      : null;
  const currentHistory =
    historyState && historyState.academyId === activeAcademyId
      ? historyState
      : null;
  const comparison = currentComparison?.data ?? null;
  const history = currentHistory?.data ?? null;
  const series = comparison?.series ?? [];
  const isInitialLoading =
    (isLoadingComparison && !currentComparison) ||
    (isLoadingHistory && !currentHistory);

  const weightPoints = useMemo(
    () =>
      series
        .filter((item) => item.weightKg !== null)
        .map((item) => ({ date: item.assessedOn, value: item.weightKg! })),
    [series],
  );

  const bodyFatPoints = useMemo(
    () =>
      series
        .filter((item) => item.bodyFatPercent !== null)
        .map((item) => ({
          date: item.assessedOn,
          value: item.bodyFatPercent!,
        })),
    [series],
  );

  const nonEmptyMeasurementDeltas = useMemo(() => {
    if (!comparison) {
      return [];
    }
    return MEASUREMENT_LABELS.map(({ key, label }) => ({
      key,
      label,
      metric: comparison.measurements[key],
    })).filter((entry) => entry.metric !== null);
  }, [comparison]);

  const effectiveBaseId = baseId || comparison?.baseAssessmentId || '';
  const effectiveTargetId = targetId || comparison?.targetAssessmentId || '';

  const optionLabels = useMemo(() => {
    const counts = new Map<string, number>();
    for (const item of series) {
      counts.set(item.assessedOn, (counts.get(item.assessedOn) ?? 0) + 1);
    }
    const seen = new Map<string, number>();
    return series.map((item) => {
      const dateLabel = formatLocalDate(item.assessedOn);
      if ((counts.get(item.assessedOn) ?? 0) > 1) {
        const nextIndex = (seen.get(item.assessedOn) ?? 0) + 1;
        seen.set(item.assessedOn, nextIndex);
        return { id: item.id, label: `${dateLabel} (#${nextIndex})` };
      }
      return { id: item.id, label: dateLabel };
    });
  }, [series]);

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
              Avaliações físicas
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
        {isInitialLoading && (
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando suas avaliações físicas...
          </div>
        )}

        {currentComparison?.error && (
          <div
            role="alert"
            className="flex flex-col items-start gap-2 rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-700 sm:flex-row sm:items-center sm:justify-between"
          >
            <span>{currentComparison.error}</span>
            <button
              type="button"
              onClick={handleRetryComparison}
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 transition hover:bg-red-100 sm:min-h-0 sm:px-3 sm:py-1.5"
            >
              Tentar novamente
            </button>
          </div>
        )}

        {comparison && !currentComparison?.error && series.length === 0 && (
          <section className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center shadow-sm">
            <h2 className="text-lg font-semibold text-slate-900">
              Nenhuma avaliação registrada ainda
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Quando seu profissional registrar avaliações físicas, você poderá
              acompanhar sua evolução e gráficos por aqui.
            </p>
          </section>
        )}

        {comparison && !currentComparison?.error && series.length > 0 && (
          <>
            <section
              aria-labelledby="comparison-heading"
              className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
            >
              <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h2
                      id="comparison-heading"
                      className="text-lg font-semibold text-slate-900"
                    >
                      Comparativo de evolução
                    </h2>
                    {isLoadingComparison && (
                      <span role="status" className="text-xs text-slate-500">
                        Atualizando...
                      </span>
                    )}
                  </div>
                  {comparison.baseAssessedOn && comparison.targetAssessedOn ? (
                    <p className="mt-0.5 text-xs text-slate-500">
                      De {formatLocalDate(comparison.baseAssessedOn)} para{' '}
                      {formatLocalDate(comparison.targetAssessedOn)}
                    </p>
                  ) : (
                    <p className="mt-0.5 text-xs text-slate-500">
                      Registre pelo menos duas avaliações para comparar variações.
                    </p>
                  )}
                  {series.length >= MAX_SERIES_POINTS && (
                    <p className="mt-0.5 text-xs font-medium text-amber-800">
                      Exibindo as {MAX_SERIES_POINTS} avaliações mais recentes no
                      comparativo e gráficos.
                    </p>
                  )}
                </div>

                {series.length >= 2 && (
                  <div className="grid grid-cols-2 gap-2 sm:flex sm:items-center">
                    <label className="block min-w-0 text-xs font-medium text-slate-600">
                      Base
                      <select
                        aria-label="Avaliação base"
                        value={effectiveBaseId}
                        onChange={(event) => {
                          setBaseId(event.target.value);
                          if (!targetId && comparison.targetAssessmentId) {
                            setTargetId(comparison.targetAssessmentId);
                          }
                        }}
                        className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
                      >
                        {optionLabels.map((option) => (
                          <option key={option.id} value={option.id}>
                            {option.label}
                          </option>
                        ))}
                      </select>
                    </label>

                    <label className="block min-w-0 text-xs font-medium text-slate-600">
                      Comparar com
                      <select
                        aria-label="Avaliação alvo"
                        value={effectiveTargetId}
                        onChange={(event) => {
                          setTargetId(event.target.value);
                          if (!baseId && comparison.baseAssessmentId) {
                            setBaseId(comparison.baseAssessmentId);
                          }
                        }}
                        className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
                      >
                        {optionLabels.map((option) => (
                          <option key={option.id} value={option.id}>
                            {option.label}
                          </option>
                        ))}
                      </select>
                    </label>
                  </div>
                )}
              </div>

              <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-3">
                <div className="min-w-0 rounded-xl bg-slate-50 p-4">
                  <p className="text-xs font-medium text-slate-500">Peso</p>
                  <p className="mt-1 text-xl font-bold text-slate-900">
                    {formatMetric(comparison.weightKg?.to ?? null, 'kg')}
                  </p>
                  <p className="mt-1 text-xs font-medium text-slate-600">
                    {formatDeltaText(comparison.weightKg, 'kg')}
                  </p>
                </div>

                <div className="min-w-0 rounded-xl bg-slate-50 p-4">
                  <p className="text-xs font-medium text-slate-500">Altura</p>
                  <p className="mt-1 text-xl font-bold text-slate-900">
                    {formatMetric(comparison.heightCm?.to ?? null, 'cm')}
                  </p>
                  <p className="mt-1 text-xs font-medium text-slate-600">
                    {formatDeltaText(comparison.heightCm, 'cm')}
                  </p>
                </div>

                <div className="min-w-0 rounded-xl bg-slate-50 p-4">
                  <p className="text-xs font-medium text-slate-500">
                    % de gordura
                  </p>
                  <p className="mt-1 text-xl font-bold text-slate-900">
                    {formatMetric(comparison.bodyFatPercent?.to ?? null, '%')}
                  </p>
                  <p className="mt-1 text-xs font-medium text-slate-600">
                    {formatDeltaText(comparison.bodyFatPercent, '%')}
                  </p>
                </div>
              </div>

              {nonEmptyMeasurementDeltas.length > 0 && (
                <div className="mt-4 grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                  {nonEmptyMeasurementDeltas.map(({ key, label, metric }) => (
                    <div
                      key={key}
                      className="min-w-0 rounded-xl border border-slate-100 bg-slate-50 p-3"
                    >
                      <p className="text-xs font-medium text-slate-500">
                        {label}
                      </p>
                      <p className="mt-0.5 text-sm font-bold text-slate-900">
                        {formatMetric(metric?.to ?? null, 'cm')}
                      </p>
                      <p className="mt-0.5 text-[11px] text-slate-600">
                        {formatDeltaText(metric, 'cm')}
                      </p>
                    </div>
                  ))}
                </div>
              )}
            </section>

            <section
              aria-labelledby="charts-heading"
              className="grid gap-4 sm:grid-cols-2"
            >
              <h2 id="charts-heading" className="sr-only">
                Gráficos de evolução
              </h2>
              <AssessmentTrendChart
                title="Evolução do peso"
                unit="kg"
                points={weightPoints}
              />
              <AssessmentTrendChart
                title="Evolução do % de gordura"
                unit="%"
                points={bodyFatPoints}
              />
            </section>
          </>
        )}

        {currentHistory?.error && (
          <div
            role="alert"
            className="flex flex-col items-start gap-2 rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-700 sm:flex-row sm:items-center sm:justify-between"
          >
            <span>{currentHistory.error}</span>
            <button
              type="button"
              onClick={handleRetryHistory}
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 transition hover:bg-red-100 sm:min-h-0 sm:px-3 sm:py-1.5"
            >
              Tentar novamente
            </button>
          </div>
        )}

        {history && !currentHistory?.error && history.items.length > 0 && (
          <section
            aria-labelledby="history-heading"
            className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2
                id="history-heading"
                className="text-lg font-semibold text-slate-900"
              >
                Histórico de avaliações
              </h2>
              {isLoadingHistory && (
                <span role="status" className="text-xs text-slate-500">
                  Atualizando...
                </span>
              )}
            </div>

            <ul className="mt-4 divide-y divide-slate-100">
              {history.items.map((item) => (
                <li
                  key={item.id}
                  className="flex flex-col gap-1 py-3 sm:flex-row sm:items-center sm:justify-between"
                >
                  <span className="text-sm font-semibold text-slate-900">
                    {formatLocalDate(item.assessedOn)}
                  </span>
                  <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-600">
                    <span>Peso: {formatMetric(item.weightKg, 'kg')}</span>
                    <span>Altura: {formatMetric(item.heightCm, 'cm')}</span>
                    <span>
                      Gordura: {formatMetric(item.bodyFatPercent, '%')}
                    </span>
                  </div>
                </li>
              ))}
            </ul>

            {history.totalPages > 1 && (
              <nav
                aria-label="Paginação de avaliações"
                className="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-4 text-sm"
              >
                <button
                  type="button"
                  disabled={page <= 0 || isLoadingHistory}
                  onClick={() => setPage((current) => Math.max(0, current - 1))}
                  className="min-h-11 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-0 sm:px-3 sm:py-1.5"
                >
                  ← Anterior
                </button>
                <span className="text-xs text-slate-600">
                  Página {history.page + 1} de {history.totalPages}
                </span>
                <button
                  type="button"
                  disabled={page + 1 >= history.totalPages || isLoadingHistory}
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
