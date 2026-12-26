import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { Badge, type BadgeVariant } from '../components/ui/Badge.tsx';
import { Button } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { FormField, inputClasses } from '../components/ui/FormField.tsx';
import {
  buildDescribedBy,
  extractFieldErrors,
} from '../components/ui/formValidation.ts';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import {
  createStudentExerciseRequest,
  fetchStudentExerciseRequests,
} from '../student/api.ts';
import { formatDateTime } from '../student/format.ts';
import type {
  ExerciseRequestResponse,
  ExerciseRequestStatus,
  ExerciseRequestType,
} from '../student/types.ts';

const STATUS_META: Record<ExerciseRequestStatus, { label: string; variant: BadgeVariant }> = {
  PENDING: { label: 'Pendente', variant: 'warning' },
  APPROVED: { label: 'Aprovada', variant: 'success' },
  REJECTED: { label: 'Recusada', variant: 'danger' },
};

const TYPE_LABELS: Record<ExerciseRequestType, string> = {
  ADD_EXERCISE: 'Incluir exercício',
  REPLACE_EXERCISE: 'Substituir exercício',
};

/** Página para o aluno solicitar inclusão ou alteração de exercício ao profissional (EXE-09). */
export function StudentExerciseRequestsPage() {
  const {
    user,
    accessToken,
    selectedAcademyId,
    selectAcademy,
    clearSession,
  } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user ? getMembershipsForRole(user, 'STUDENT') : [];
  const activeMembership =
    availableMemberships.find((m) => m.academyId === selectedAcademyId) ??
    availableMemberships[0];
  const activeAcademyId = activeMembership?.academyId ?? null;

  const [items, setItems] = useState<ExerciseRequestResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [requestType, setRequestType] = useState<ExerciseRequestType>('ADD_EXERCISE');
  const [exerciseName, setExerciseName] = useState('');
  const [reason, setReason] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const exerciseNameRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);

  const handleError = useCallback(
    (error: unknown, fallback: string): string | null => {
      if (isAbortError(error)) {
        return null;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return null;
      }
      return error instanceof ApiError ? error.message : fallback;
    },
    [clearSession, navigate],
  );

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
    setLoadError(null);

    fetchStudentExerciseRequests({
      accessToken,
      academyId: activeAcademyId,
      signal: controller.signal,
    })
      .then((data) => {
        if (!controller.signal.aborted) {
          setItems(data);
        }
      })
      .catch((error: unknown) => {
        const message = handleError(
          error,
          'Não foi possível carregar suas solicitações.',
        );
        if (message && !controller.signal.aborted) {
          setLoadError(message);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, handleError, reloadKey]);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || isSubmitting) {
      return;
    }

    const trimmedName = exerciseName.trim();
    const trimmedReason = reason.trim();
    const errors: Record<string, string> = {};

    if (!trimmedName) {
      errors.requestedExerciseName = 'Informe o nome do exercício.';
    } else if (trimmedName.length > 120) {
      errors.requestedExerciseName = 'Nome deve ter no máximo 120 caracteres.';
    }
    if (!trimmedReason) {
      errors.reason = 'Explique o motivo da solicitação.';
    } else if (trimmedReason.length > 500) {
      errors.reason = 'Motivo deve ter no máximo 500 caracteres.';
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setFormError(null);
      if (errors.requestedExerciseName) {
        exerciseNameRef.current?.focus();
      } else if (errors.reason) {
        reasonRef.current?.focus();
      }
      return;
    }

    setIsSubmitting(true);
    setFieldErrors({});
    setFormError(null);
    setSuccessMessage(null);

    try {
      const created = await createStudentExerciseRequest(
        { accessToken, academyId: activeAcademyId },
        {
          requestType,
          requestedExerciseName: trimmedName,
          reason: trimmedReason,
        },
      );
      setItems((prev) => [created, ...prev]);
      setExerciseName('');
      setReason('');
      setSuccessMessage(
        'Solicitação enviada para análise do seu profissional. Você será notificado quando houver resposta.',
      );
    } catch (error) {
      const backendFieldErrors = extractFieldErrors(error);
      if (Object.keys(backendFieldErrors).length > 0) {
        setFieldErrors(backendFieldErrors);
        if (backendFieldErrors.requestedExerciseName) {
          exerciseNameRef.current?.focus();
        } else if (backendFieldErrors.reason) {
          reasonRef.current?.focus();
        }
      }
      const message = handleError(
        error,
        'Não foi possível enviar sua solicitação.',
      );
      if (message) {
        setFormError(message);
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <div className="min-h-screen bg-canvas text-ink">
      <header className="border-b border-border-default bg-surface">
        <div className="mx-auto max-w-4xl px-4 py-4 sm:px-6 sm:py-5">
          <Link
            to={ROUTES.studentWorkoutPlan}
            className="inline-flex min-h-11 items-center text-xs font-semibold tracking-wide text-ink-subtle uppercase hover:text-ink sm:min-h-0"
          >
            ← Voltar para ficha atual
          </Link>
          <h1 className="mt-1 text-xl font-bold tracking-tight text-ink sm:text-2xl">
            Solicitações de exercício
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Peça inclusão ou substituição de exercício. A ficha só é alterada após análise do profissional.
          </p>
        </div>
      </header>

      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto max-w-4xl space-y-6 px-4 pt-5 pb-[calc(5.5rem+env(safe-area-inset-bottom))] sm:px-6 sm:py-8"
      >
        <section
          aria-labelledby="new-request-heading"
          className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
        >
          <h2 id="new-request-heading" className="text-lg font-semibold text-ink">
            Nova solicitação
          </h2>

          <form onSubmit={handleSubmit} noValidate className="mt-4 space-y-4">
            {formError && <FormAlert variant="error">{formError}</FormAlert>}
            {successMessage && (
              <FormAlert variant="success">{successMessage}</FormAlert>
            )}

            <FormField id="request-type" label="Tipo de solicitação" required>
              <select
                id="request-type"
                value={requestType}
                aria-required="true"
                onChange={(e) => setRequestType(e.target.value as ExerciseRequestType)}
                className={inputClasses(false)}
              >
                <option value="ADD_EXERCISE">Incluir exercício</option>
                <option value="REPLACE_EXERCISE">Substituir exercício</option>
              </select>
            </FormField>

            <FormField
              id="request-exercise-name"
              label="Nome do exercício desejado"
              required
              error={fieldErrors.requestedExerciseName}
            >
              <input
                ref={exerciseNameRef}
                id="request-exercise-name"
                type="text"
                maxLength={120}
                value={exerciseName}
                onChange={(e) => {
                  setExerciseName(e.target.value);
                  setFieldErrors((prev) => ({
                    ...prev,
                    requestedExerciseName: '',
                  }));
                }}
                aria-required="true"
                aria-invalid={Boolean(fieldErrors.requestedExerciseName)}
                aria-describedby={buildDescribedBy(
                  fieldErrors.requestedExerciseName &&
                    'request-exercise-name-error',
                )}
                className={inputClasses(Boolean(fieldErrors.requestedExerciseName))}
              />
            </FormField>

            <FormField
              id="request-reason"
              label="Motivo da solicitação"
              required
              error={fieldErrors.reason}
            >
              <textarea
                ref={reasonRef}
                id="request-reason"
                rows={3}
                maxLength={500}
                value={reason}
                onChange={(e) => {
                  setReason(e.target.value);
                  setFieldErrors((prev) => ({ ...prev, reason: '' }));
                }}
                aria-required="true"
                aria-invalid={Boolean(fieldErrors.reason)}
                aria-describedby={buildDescribedBy(
                  fieldErrors.reason && 'request-reason-error',
                )}
                className={inputClasses(Boolean(fieldErrors.reason))}
              />
            </FormField>

            <div className="flex justify-end">
              <Button type="submit" disabled={isSubmitting}>
                {isSubmitting ? 'Enviando...' : 'Enviar solicitação'}
              </Button>
            </div>
          </form>
        </section>

        <section aria-labelledby="requests-history-heading" className="space-y-3">
          <h2
            id="requests-history-heading"
            className="text-sm font-semibold tracking-wide text-ink-muted uppercase"
          >
            Minhas solicitações
          </h2>

          {isLoading ? (
            <LoadingState message="Carregando solicitações..." />
          ) : loadError ? (
            <ErrorState
              message={loadError}
              onRetry={() => setReloadKey((prev) => prev + 1)}
              retryAriaLabel="Tentar carregar solicitações novamente"
            />
          ) : items.length === 0 ? (
            <EmptyState
              variant="compact"
              title="Nenhuma solicitação enviada ainda"
              description="Use o formulário acima quando quiser sugerir um exercício ou pedir uma substituição."
            />
          ) : (
            <ul className="space-y-3">
              {items.map((item) => {
                const statusMeta = STATUS_META[item.status];
                return (
                  <li
                    key={item.id}
                    className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="break-words text-base font-semibold text-ink">
                          {item.requestedExerciseName}
                        </h3>
                        <Badge variant="neutral">
                          {TYPE_LABELS[item.requestType]}
                        </Badge>
                      </div>
                      <Badge variant={statusMeta.variant}>
                        {statusMeta.label}
                      </Badge>
                    </div>
                    <p className="mt-2 break-words text-sm text-ink-muted">
                      {item.reason}
                    </p>
                    {item.reviewNote && (
                      <p className="mt-3 rounded-lg border border-border-default bg-canvas p-3 text-sm text-ink">
                        <span className="font-semibold">Resposta do profissional:</span>{' '}
                        {item.reviewNote}
                      </p>
                    )}
                    <p className="mt-2 text-xs text-ink-subtle">
                      Enviada em {formatDateTime(item.createdAt)}
                      {item.reviewedAt
                        ? ` · Analisada em ${formatDateTime(item.reviewedAt)}`
                        : ''}
                    </p>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
      </main>
    </div>
  );
}
