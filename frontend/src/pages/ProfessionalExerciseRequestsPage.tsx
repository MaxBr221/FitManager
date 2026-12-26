import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { Badge, type BadgeVariant } from '../components/ui/Badge.tsx';
import { Button } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { inputClasses } from '../components/ui/FormField.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import {
  listExerciseRequests,
  reviewExerciseRequest,
} from '../professional/api.ts';
import type {
  ExerciseRequestResponse,
  ExerciseRequestStatus,
} from '../professional/types.ts';

const STATUS_META: Record<
  ExerciseRequestStatus,
  { label: string; variant: BadgeVariant }
> = {
  PENDING: { label: 'Pendente', variant: 'warning' },
  APPROVED: { label: 'Aprovada', variant: 'success' },
  REJECTED: { label: 'Recusada', variant: 'danger' },
};

/** Revisão de solicitações de exercício enviadas pelos alunos (EXE-09). */
export function ProfessionalExerciseRequestsPage() {
  const { user, accessToken, selectedAcademyId, clearSession } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];
  const activeAcademyId =
    availableMemberships.find((m) => m.academyId === selectedAcademyId)
      ?.academyId ?? availableMemberships[0]?.academyId ?? null;

  const [statusFilter, setStatusFilter] = useState<ExerciseRequestStatus | ''>('PENDING');
  const [items, setItems] = useState<ExerciseRequestResponse[]>([]);
  const [notes, setNotes] = useState<Record<string, string>>({});
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const handleError = useCallback(
    (err: unknown, fallback: string): string | null => {
      if (isAbortError(err)) {
        return null;
      }
      if (err instanceof ApiError && err.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return null;
      }
      return err instanceof ApiError ? err.message : fallback;
    },
    [clearSession, navigate],
  );

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }
    const controller = new AbortController();
    setIsLoading(true);
    setError(null);
    listExerciseRequests(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      statusFilter || null,
    )
      .then((data) => {
        if (!controller.signal.aborted) {
          setItems(data);
        }
      })
      .catch((err: unknown) => {
        const msg = handleError(err, 'Não foi possível carregar as solicitações.');
        if (msg && !controller.signal.aborted) {
          setError(msg);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      });
    return () => controller.abort();
  }, [accessToken, activeAcademyId, statusFilter, handleError, reloadKey]);

  async function handleReview(
    requestId: string,
    decision: 'APPROVED' | 'REJECTED',
  ) {
    if (!accessToken || !activeAcademyId || busyId) {
      return;
    }
    setBusyId(requestId);
    setFeedback(null);
    try {
      await reviewExerciseRequest(
        { accessToken, academyId: activeAcademyId },
        requestId,
        decision,
        notes[requestId],
      );
      setFeedback({
        variant: 'success',
        message:
          decision === 'APPROVED'
            ? 'Solicitação aprovada e aluno notificado.'
            : 'Solicitação recusada e aluno notificado.',
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível revisar a solicitação.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setBusyId(null);
    }
  }

  return (
    <section className="mx-auto max-w-5xl space-y-6">
      <header>
        <h1 className="text-2xl font-bold tracking-tight text-ink">
          Solicitações de exercício
        </h1>
        <p className="mt-1 text-sm text-ink-muted">
          Analise pedidos de inclusão ou substituição enviados pelos alunos. A aprovação nunca altera fichas automaticamente.
        </p>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      <div className="flex flex-wrap gap-2" role="group" aria-label="Filtrar solicitações">
        {(
          [
            { key: 'PENDING', label: 'Pendentes' },
            { key: 'APPROVED', label: 'Aprovadas' },
            { key: 'REJECTED', label: 'Recusadas' },
            { key: '', label: 'Todas' },
          ] as const
        ).map((item) => (
          <Button
            key={item.key || 'all'}
            size="sm"
            variant={statusFilter === item.key ? 'primary' : 'secondary'}
            aria-pressed={statusFilter === item.key}
            onClick={() => setStatusFilter(item.key)}
          >
            {item.label}
          </Button>
        ))}
      </div>

      {isLoading ? (
        <LoadingState message="Carregando solicitações..." />
      ) : error ? (
        <ErrorState
          message={error}
          onRetry={() => setReloadKey((k) => k + 1)}
          retryAriaLabel="Tentar carregar solicitações novamente"
        />
      ) : items.length === 0 ? (
        <EmptyState
          title="Nenhuma solicitação encontrada"
          description="Não há solicitações para o filtro selecionado."
        />
      ) : (
        <ul className="space-y-3">
          {items.map((item) => {
            const meta = STATUS_META[item.status];
            return (
              <li
                key={item.id}
                className="space-y-3 rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="break-words text-base font-semibold text-ink">
                      {item.requestedExerciseName}
                    </h2>
                    <Badge variant="neutral">
                      {item.requestType === 'ADD_EXERCISE'
                        ? 'Incluir'
                        : 'Substituir'}
                    </Badge>
                  </div>
                  <Badge variant={meta.variant}>{meta.label}</Badge>
                </div>

                <p className="break-words text-sm text-ink-muted">{item.reason}</p>

                {item.status === 'PENDING' ? (
                  <div className="space-y-2 border-t border-border-default pt-3">
                    <input
                      type="text"
                      maxLength={500}
                      placeholder="Observação opcional ao aluno"
                      value={notes[item.id] ?? ''}
                      onChange={(e) =>
                        setNotes((prev) => ({
                          ...prev,
                          [item.id]: e.target.value,
                        }))
                      }
                      className={inputClasses(false, 'mt-0')}
                    />
                    <div className="flex gap-2">
                      <Button
                        size="sm"
                        disabled={busyId === item.id}
                        onClick={() => void handleReview(item.id, 'APPROVED')}
                      >
                        Aprovar
                      </Button>
                      <Button
                        size="sm"
                        variant="danger"
                        disabled={busyId === item.id}
                        onClick={() => void handleReview(item.id, 'REJECTED')}
                      >
                        Recusar
                      </Button>
                    </div>
                  </div>
                ) : item.reviewNote ? (
                  <p className="text-xs text-ink-subtle">
                    Resposta registrada: {item.reviewNote}
                  </p>
                ) : null}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
