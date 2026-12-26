import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { Badge, type BadgeVariant } from '../components/ui/Badge.tsx';
import { Button } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { FormField, inputClasses } from '../components/ui/FormField.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import {
  archiveWorkoutPlan,
  createWorkoutPlan,
  duplicateWorkoutPlan,
  listStudents,
  listStudentWorkoutPlans,
  releaseWorkoutPlan,
} from '../professional/api.ts';
import type { StudentResponse, WorkoutPlanResponse } from '../professional/types.ts';
import type { WorkoutPlanStatus } from '../student/types.ts';

const PLAN_STATUS_META: Record<
  WorkoutPlanStatus,
  { label: string; variant: BadgeVariant }
> = {
  DRAFT: { label: 'Rascunho', variant: 'warning' },
  RELEASED: { label: 'Liberada', variant: 'success' },
  ARCHIVED: { label: 'Arquivada', variant: 'neutral' },
};

/** Gestão de fichas de treino por aluno na Área do Profissional (TRE-01..TRE-11). */
export function ProfessionalWorkoutPlansPage() {
  const { user, accessToken, selectedAcademyId, clearSession } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];
  const activeAcademyId =
    availableMemberships.find((m) => m.academyId === selectedAcademyId)
      ?.academyId ?? availableMemberships[0]?.academyId ?? null;

  const [students, setStudents] = useState<StudentResponse[]>([]);
  const [selectedStudentId, setSelectedStudentId] = useState<string>('');
  const [plans, setPlans] = useState<WorkoutPlanResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);

  const [title, setTitle] = useState('');
  const [goal, setGoal] = useState('');
  const [notes, setNotes] = useState('');
  const [isSaving, setIsSaving] = useState(false);
  const [busyPlanId, setBusyPlanId] = useState<string | null>(null);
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
    listStudents(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      { page: 0, size: 100 },
    )
      .then((page) => {
        if (controller.signal.aborted) {
          return;
        }
        setStudents(page.items);
        setSelectedStudentId((prev) =>
          page.items.some((s) => s.studentId === prev)
            ? prev
            : (page.items[0]?.studentId ?? ''),
        );
      })
      .catch((err: unknown) => {
        const msg = handleError(err, 'Não foi possível carregar os alunos.');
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
  }, [accessToken, activeAcademyId, handleError]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId || !selectedStudentId) {
      setPlans([]);
      return;
    }
    const controller = new AbortController();
    listStudentWorkoutPlans(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      selectedStudentId,
    )
      .then((data) => {
        if (!controller.signal.aborted) {
          setPlans(data);
        }
      })
      .catch((err: unknown) => {
        const msg = handleError(err, 'Não foi possível carregar as fichas.');
        if (msg && !controller.signal.aborted) {
          setError(msg);
        }
      });
    return () => controller.abort();
  }, [accessToken, activeAcademyId, selectedStudentId, handleError, reloadKey]);

  async function handleCreatePlan(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || !selectedStudentId || isSaving) {
      return;
    }
    if (!title.trim()) {
      setFeedback({ variant: 'error', message: 'Informe o título da ficha.' });
      return;
    }
    setIsSaving(true);
    setFeedback(null);
    try {
      await createWorkoutPlan(
        { accessToken, academyId: activeAcademyId },
        selectedStudentId,
        {
          title: title.trim(),
          goal: goal.trim() || null,
          notes: notes.trim() || null,
        },
      );
      setTitle('');
      setGoal('');
      setNotes('');
      setFeedback({ variant: 'success', message: 'Ficha criada em rascunho.' });
      setReloadKey((k) => k + 1);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível criar a ficha.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleAction(
    planId: string,
    action: 'release' | 'archive' | 'duplicate',
  ) {
    if (!accessToken || !activeAcademyId || busyPlanId) {
      return;
    }
    setBusyPlanId(planId);
    setFeedback(null);
    try {
      const opts = { accessToken, academyId: activeAcademyId };
      if (action === 'release') {
        await releaseWorkoutPlan(opts, planId);
        setFeedback({ variant: 'success', message: 'Ficha liberada ao aluno.' });
      } else if (action === 'archive') {
        await archiveWorkoutPlan(opts, planId);
        setFeedback({ variant: 'success', message: 'Ficha arquivada.' });
      } else {
        await duplicateWorkoutPlan(opts, planId);
        setFeedback({ variant: 'success', message: 'Ficha duplicada em rascunho.' });
      }
      setReloadKey((k) => k + 1);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível atualizar a ficha.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setBusyPlanId(null);
    }
  }

  return (
    <section className="mx-auto max-w-5xl space-y-6">
      <header>
        <h1 className="text-2xl font-bold tracking-tight text-ink">Fichas</h1>
        <p className="mt-1 text-sm text-ink-muted">
          Crie rascunhos, libere fichas vigentes, duplique ou arquive históricos.
        </p>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {isLoading ? (
        <LoadingState message="Carregando alunos..." />
      ) : error ? (
        <ErrorState
          message={error}
          onRetry={() => setReloadKey((k) => k + 1)}
          retryAriaLabel="Tentar carregar fichas novamente"
        />
      ) : students.length === 0 ? (
        <EmptyState
          title="Nenhum aluno cadastrado"
          description="Cadastre um aluno primeiro na seção Alunos para criar fichas."
        />
      ) : (
        <>
          <div className="max-w-md">
            <FormField id="plan-student" label="Selecionar aluno">
              <select
                id="plan-student"
                value={selectedStudentId}
                onChange={(e) => setSelectedStudentId(e.target.value)}
                className={inputClasses(false)}
              >
                {students.map((s) => (
                  <option key={s.studentId} value={s.studentId}>
                    {s.name} ({s.email})
                  </option>
                ))}
              </select>
            </FormField>
          </div>

          <form
            onSubmit={handleCreatePlan}
            className="space-y-4 rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
          >
            <h2 className="text-base font-semibold text-ink">Nova ficha (rascunho)</h2>
            <div className="grid gap-4 sm:grid-cols-2">
              <FormField id="plan-title" label="Título" required>
                <input
                  id="plan-title"
                  type="text"
                  maxLength={120}
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
              <FormField id="plan-goal" label="Objetivo (opcional)">
                <input
                  id="plan-goal"
                  type="text"
                  maxLength={200}
                  value={goal}
                  onChange={(e) => setGoal(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
              <FormField id="plan-notes" label="Observações (opcional)" className="sm:col-span-2">
                <textarea
                  id="plan-notes"
                  rows={2}
                  maxLength={2000}
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
            </div>
            <div className="flex justify-end">
              <Button type="submit" disabled={isSaving}>
                {isSaving ? 'Criando...' : 'Criar ficha'}
              </Button>
            </div>
          </form>

          {plans.length === 0 ? (
            <EmptyState
              variant="compact"
              title="Nenhuma ficha para este aluno"
              description="Use o formulário acima para criar a primeira ficha."
            />
          ) : (
            <ul className="space-y-3">
              {plans.map((plan) => {
                const meta = PLAN_STATUS_META[plan.status];
                return (
                  <li
                    key={plan.id}
                    className="flex flex-col gap-3 rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="break-words text-base font-semibold text-ink">
                          {plan.title}
                        </h3>
                        <Badge variant={meta.variant}>{meta.label}</Badge>
                      </div>
                      {plan.goal && (
                        <p className="mt-1 break-words text-sm text-ink-muted">
                          {plan.goal}
                        </p>
                      )}
                    </div>

                    <div className="flex flex-wrap gap-2">
                      {plan.status === 'DRAFT' && (
                        <Button
                          size="sm"
                          disabled={busyPlanId === plan.id}
                          onClick={() => void handleAction(plan.id, 'release')}
                        >
                          Liberar
                        </Button>
                      )}
                      {plan.status !== 'ARCHIVED' && (
                        <Button
                          size="sm"
                          variant="secondary"
                          disabled={busyPlanId === plan.id}
                          onClick={() => void handleAction(plan.id, 'archive')}
                        >
                          Arquivar
                        </Button>
                      )}
                      <Button
                        size="sm"
                        variant="ghost"
                        disabled={busyPlanId === plan.id}
                        onClick={() => void handleAction(plan.id, 'duplicate')}
                      >
                        Duplicar
                      </Button>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </>
      )}
    </section>
  );
}
