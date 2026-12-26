import { useEffect, useState } from 'react';
import { ApiError, isAbortError } from '../../auth/api.ts';
import { fetchOwnAssistantHistorySummary } from '../../student/api.ts';
import { formatVolumeKg } from '../../student/format.ts';
import type { StudentHistorySummaryResponse } from '../../student/types.ts';
import { Badge } from '../ui/Badge.tsx';
import { Button } from '../ui/Button.tsx';

interface StudentHistorySummaryCardProps {
  accessToken: string;
  academyId: string;
  onUnauthorized: () => void;
}

const WINDOW_OPTIONS = [7, 30, 90] as const;

/** Card não-bloqueante com resumo determinístico do histórico próprio do aluno (IA-02). */
export function StudentHistorySummaryCard({
  accessToken,
  academyId,
  onUnauthorized,
}: StudentHistorySummaryCardProps) {
  const [windowDays, setWindowDays] = useState<number>(30);
  const [summary, setSummary] = useState<StudentHistorySummaryResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [hasError, setHasError] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    setIsLoading(true);
    setHasError(false);

    fetchOwnAssistantHistorySummary(
      { accessToken, academyId, signal: controller.signal },
      windowDays,
    )
      .then((data) => {
        if (controller.signal.aborted) {
          return;
        }
        if (data && typeof data.summaryText === 'string') {
          setSummary(data);
        } else {
          setSummary(null);
        }
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted || isAbortError(error)) {
          return;
        }
        if (error instanceof ApiError && error.status === 401) {
          onUnauthorized();
          return;
        }
        setHasError(true);
        setSummary(null);
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, academyId, windowDays, onUnauthorized]);

  if (hasError || (!isLoading && !summary)) {
    return null;
  }

  return (
    <section
      aria-labelledby="assistant-summary-heading"
      aria-busy={isLoading}
      className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2">
          <h2 id="assistant-summary-heading" className="text-base font-semibold text-ink">
            Resumo do período
          </h2>
          <Badge variant="brand">Análise local</Badge>
          {isLoading && summary && (
            <span role="status" className="text-xs text-ink-subtle">
              Atualizando...
            </span>
          )}
        </div>

        <div className="flex flex-wrap gap-1.5" role="group" aria-label="Janela do resumo">
          {WINDOW_OPTIONS.map((days) => (
            <Button
              key={days}
              size="sm"
              variant={windowDays === days ? 'primary' : 'secondary'}
              aria-pressed={windowDays === days}
              onClick={() => setWindowDays(days)}
            >
              {days}d
            </Button>
          ))}
        </div>
      </div>

      {isLoading && !summary ? (
        <p role="status" className="mt-3 text-sm text-ink-muted">
          Calculando resumo...
        </p>
      ) : summary ? (
        <div className="mt-3 space-y-3">
          <p className="text-sm leading-relaxed text-ink">
            {summary.summaryText.replace(/(\d+)\.(\d{2}) kg/g, (_, intPart, decPart) =>
              `${Number(`${intPart}.${decPart}`).toLocaleString('pt-BR', {
                minimumFractionDigits: 2,
                maximumFractionDigits: 2,
              })} kg`,
            )}
          </p>
          <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            <div className="rounded-xl bg-canvas p-3">
              <dt className="text-xs text-ink-subtle">Concluídas</dt>
              <dd className="mt-0.5 text-lg font-bold text-ink">
                {summary.completedSessions}
              </dd>
            </div>
            <div className="rounded-xl bg-canvas p-3">
              <dt className="text-xs text-ink-subtle">Séries concluídas</dt>
              <dd className="mt-0.5 text-lg font-bold text-ink">
                {summary.completedSets}
              </dd>
            </div>
            <div className="rounded-xl bg-canvas p-3">
              <dt className="text-xs text-ink-subtle">Volume total</dt>
              <dd className="mt-0.5 text-lg font-bold text-ink">
                {formatVolumeKg(summary.totalVolumeKg)}
              </dd>
            </div>
            <div className="rounded-xl bg-canvas p-3">
              <dt className="text-xs text-ink-subtle">Avaliações</dt>
              <dd className="mt-0.5 text-lg font-bold text-ink">
                {summary.assessmentsCount}
              </dd>
            </div>
          </dl>
          <p className="text-xs text-ink-subtle">{summary.disclaimer}</p>
        </div>
      ) : null}
    </section>
  );
}
