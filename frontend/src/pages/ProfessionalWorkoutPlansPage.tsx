import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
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
  addPrescribedExercise,
  archiveWorkoutPlan,
  createWorkoutDay,
  createWorkoutPlan,
  deletePrescribedExercise,
  deleteWorkoutDay,
  duplicateWorkoutPlan,
  listExercises,
  listPrescribedExercises,
  listStudents,
  listStudentWorkoutPlans,
  listWorkoutDays,
  releaseWorkoutPlan,
  reorderPrescribedExercises,
  updatePrescribedExercise,
} from '../professional/api.ts';
import {
  resolveTemplateExercises,
  WORKOUT_PLAN_TEMPLATES,
  type WorkoutPlanTemplate,
} from '../professional/templates.ts';
import type {
  ExerciseResponse,
  PrescribedExerciseResponse,
  StudentResponse,
  WorkoutDayResponse,
  WorkoutPlanResponse,
} from '../professional/types.ts';
import { formatMuscleGroup } from '../student/format.ts';
import type { WorkoutPlanStatus } from '../student/types.ts';

const PLAN_STATUS_META: Record<
  WorkoutPlanStatus,
  { label: string; variant: BadgeVariant }
> = {
  DRAFT: { label: 'Rascunho', variant: 'warning' },
  RELEASED: { label: 'Liberada', variant: 'success' },
  ARCHIVED: { label: 'Arquivada', variant: 'neutral' },
};

/** Gestão completa de fichas: rascunho -> divisões -> exercícios prescritos -> liberação. */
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
  const [catalog, setCatalog] = useState<ExerciseResponse[]>([]);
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

  // Editor de divisões e exercícios da ficha selecionada
  const [openPlanId, setOpenPlanId] = useState<string | null>(null);
  const [days, setDays] = useState<WorkoutDayResponse[]>([]);
  const [exercisesByDay, setExercisesByDay] = useState<
    Record<string, PrescribedExerciseResponse[]>
  >({});
  const [editorLoading, setEditorLoading] = useState(false);
  const [dayCode, setDayCode] = useState('');
  const [dayTitle, setDayTitle] = useState('');
  const [dayBusy, setDayBusy] = useState(false);

  const [exerciseSearch, setExerciseSearch] = useState('');
  const [activeDayForAdd, setActiveDayForAdd] = useState<string | null>(null);
  const [selectedExerciseId, setSelectedExerciseId] = useState('');
  const [setsInput, setSetsInput] = useState('3');
  const [repsInput, setRepsInput] = useState('10-12');
  const [loadInput, setLoadInput] = useState('');
  const [restInput, setRestInput] = useState('60');
  const [prescribedNotes, setPrescribedNotes] = useState('');
  const [exBusy, setExBusy] = useState(false);
  const [templateBusyId, setTemplateBusyId] = useState<string | null>(null);
  const [editingPeId, setEditingPeId] = useState<string | null>(null);
  const [editSets, setEditSets] = useState('');
  const [editReps, setEditReps] = useState('');
  const [editLoad, setEditLoad] = useState('');
  const [editRest, setEditRest] = useState('');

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
    const opts = { accessToken, academyId: activeAcademyId, signal: controller.signal };
    Promise.all([
      listStudents(opts, { page: 0, size: 100 }),
      listExercises(opts, { active: true, page: 0, size: 100 }),
    ])
      .then(([studentPage, exercisePage]) => {
        if (controller.signal.aborted) {
          return;
        }
        setStudents(studentPage.items);
        setCatalog(exercisePage.items);
        setSelectedExerciseId(
          (prev) => prev || exercisePage.items[0]?.id || '',
        );
        setSelectedStudentId((prev) =>
          studentPage.items.some((s) => s.studentId === prev)
            ? prev
            : (studentPage.items[0]?.studentId ?? ''),
        );
      })
      .catch((err: unknown) => {
        const msg = handleError(err, 'Não foi possível carregar os dados.');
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

  const loadPlanEditor = useCallback(
    async (planId: string) => {
      if (!accessToken || !activeAcademyId) {
        return;
      }
      setEditorLoading(true);
      try {
        const opts = { accessToken, academyId: activeAcademyId };
        const loadedDays = await listWorkoutDays(opts, planId);
        setDays(loadedDays);
        const entries = await Promise.all(
          loadedDays.map(async (d) => [
            d.id,
            await listPrescribedExercises(opts, planId, d.id),
          ] as const),
        );
        setExercisesByDay(Object.fromEntries(entries));
      } catch (err) {
        const msg = handleError(err, 'Não foi possível carregar as divisões.');
        if (msg) {
          setFeedback({ variant: 'error', message: msg });
        }
      } finally {
        setEditorLoading(false);
      }
    },
    [accessToken, activeAcademyId, handleError],
  );

  const filteredCatalog = useMemo(() => {
    const q = exerciseSearch.trim().toLocaleLowerCase('pt-BR');
    if (!q) {
      return catalog;
    }
    return catalog.filter((ex) =>
      ex.name.toLocaleLowerCase('pt-BR').includes(q),
    );
  }, [catalog, exerciseSearch]);

  useEffect(() => {
    if (
      filteredCatalog.length > 0 &&
      !filteredCatalog.some((ex) => ex.id === selectedExerciseId)
    ) {
      setSelectedExerciseId(filteredCatalog[0].id);
    }
  }, [filteredCatalog, selectedExerciseId]);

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
      const created = await createWorkoutPlan(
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
      setOpenPlanId(created.id);
      setReloadKey((k) => k + 1);
      await loadPlanEditor(created.id);
      setFeedback({
        variant: 'success',
        message: 'Ficha criada! Agora adicione ao menos uma divisão de treino e clique em Liberar.',
      });
    } catch (err) {
      const msg = handleError(err, 'Não foi possível criar a ficha.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleAddDay(event: FormEvent<HTMLFormElement>, planId: string) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || dayBusy) {
      return;
    }
    if (!dayTitle.trim()) {
      setFeedback({
        variant: 'error',
        message: 'Informe o título da divisão (ex.: Peito e Tríceps).',
      });
      return;
    }
    setDayBusy(true);
    setFeedback(null);
    try {
      await createWorkoutDay({ accessToken, academyId: activeAcademyId }, planId, {
        divisionCode: dayCode.trim() || null,
        title: dayTitle.trim(),
      });
      setDayCode('');
      setDayTitle('');
      await loadPlanEditor(planId);
      setFeedback({ variant: 'success', message: 'Divisão de treino adicionada.' });
    } catch (err) {
      const msg = handleError(err, 'Não foi possível adicionar a divisão.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setDayBusy(false);
    }
  }

  async function handleDeleteDay(planId: string, dayId: string) {
    if (!accessToken || !activeAcademyId || dayBusy) {
      return;
    }
    setDayBusy(true);
    try {
      await deleteWorkoutDay(
        { accessToken, academyId: activeAcademyId },
        planId,
        dayId,
      );
      await loadPlanEditor(planId);
      setFeedback({ variant: 'success', message: 'Divisão removida.' });
    } catch (err) {
      const msg = handleError(err, 'Não foi possível remover a divisão.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setDayBusy(false);
    }
  }

  async function handleAddExercise(
    event: FormEvent<HTMLFormElement>,
    planId: string,
    dayId: string,
  ) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || exBusy || !selectedExerciseId) {
      return;
    }
    const sets = Number(setsInput);
    const rest = restInput.trim() ? Number(restInput) : null;
    const load = loadInput.trim() ? Number(loadInput.replace(',', '.')) : null;
    if (!Number.isInteger(sets) || sets < 1 || sets > 50) {
      setFeedback({ variant: 'error', message: 'Séries deve ser entre 1 e 50.' });
      return;
    }
    if (!repsInput.trim()) {
      setFeedback({ variant: 'error', message: 'Informe as repetições (ex.: 10-12).' });
      return;
    }
    setExBusy(true);
    setFeedback(null);
    try {
      await addPrescribedExercise(
        { accessToken, academyId: activeAcademyId },
        planId,
        dayId,
        {
          exerciseId: selectedExerciseId,
          sets,
          reps: repsInput.trim(),
          suggestedLoadKg: load !== null && !Number.isNaN(load) ? load : null,
          restSeconds: rest !== null && !Number.isNaN(rest) ? rest : null,
          notes: prescribedNotes.trim() || null,
        },
      );
      setLoadInput('');
      setPrescribedNotes('');
      await loadPlanEditor(planId);
      setFeedback({ variant: 'success', message: 'Exercício adicionado ao treino.' });
    } catch (err) {
      const msg = handleError(err, 'Não foi possível adicionar o exercício.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setExBusy(false);
    }
  }

  async function handleApplyTemplate(template: WorkoutPlanTemplate) {
    if (!accessToken || !activeAcademyId || !selectedStudentId || templateBusyId) {
      return;
    }
    setTemplateBusyId(template.id);
    setFeedback(null);
    try {
      const opts = { accessToken, academyId: activeAcademyId };
      const plan = await createWorkoutPlan(opts, selectedStudentId, {
        title: template.name,
        goal: template.goal,
      });
      let addedExercisesCount = 0;
      for (const div of template.divisions) {
        const day = await createWorkoutDay(opts, plan.id, {
          divisionCode: div.code,
          title: div.title,
        });
        const matched = resolveTemplateExercises(catalog, div.keywords);
        for (const ex of matched) {
          await addPrescribedExercise(opts, plan.id, day.id, {
            exerciseId: ex.id,
            sets: div.sets,
            reps: div.reps,
            restSeconds: div.restSeconds,
          });
          addedExercisesCount++;
        }
      }
      setOpenPlanId(plan.id);
      setReloadKey((k) => k + 1);
      await loadPlanEditor(plan.id);
      setFeedback({
        variant: 'success',
        message: `Template "${template.name}" criado com ${template.divisions.length} divisões e ${addedExercisesCount} exercícios do catálogo! Revise e clique em Liberar.`,
      });
    } catch (err) {
      const msg = handleError(err, 'Não foi possível aplicar o template.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setTemplateBusyId(null);
    }
  }

  async function handleSaveEditExercise(
    planId: string,
    dayId: string,
    pe: PrescribedExerciseResponse,
  ) {
    if (!accessToken || !activeAcademyId || exBusy) {
      return;
    }
    const sets = Number(editSets);
    if (!Number.isInteger(sets) || sets < 1 || sets > 50 || !editReps.trim()) {
      setFeedback({
        variant: 'error',
        message: 'Séries (1–50) e repetições são obrigatórios.',
      });
      return;
    }
    const load = editLoad.trim() ? Number(editLoad.replace(',', '.')) : null;
    const rest = editRest.trim() ? Number(editRest) : null;
    setExBusy(true);
    setFeedback(null);
    try {
      await updatePrescribedExercise(
        { accessToken, academyId: activeAcademyId },
        planId,
        dayId,
        pe.id,
        {
          exerciseId: pe.exerciseId,
          sets,
          reps: editReps.trim(),
          suggestedLoadKg: load !== null && !Number.isNaN(load) ? load : null,
          restSeconds: rest !== null && !Number.isNaN(rest) ? rest : null,
          notes: pe.notes,
        },
      );
      setEditingPeId(null);
      await loadPlanEditor(planId);
      setFeedback({ variant: 'success', message: 'Exercício atualizado.' });
    } catch (err) {
      const msg = handleError(err, 'Não foi possível atualizar o exercício.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setExBusy(false);
    }
  }

  async function handleMoveExercise(
    planId: string,
    dayId: string,
    dayExercises: PrescribedExerciseResponse[],
    index: number,
    direction: -1 | 1,
  ) {
    const targetIndex = index + direction;
    if (
      !accessToken ||
      !activeAcademyId ||
      exBusy ||
      targetIndex < 0 ||
      targetIndex >= dayExercises.length
    ) {
      return;
    }
    const ids = dayExercises.map((item) => item.id);
    [ids[index], ids[targetIndex]] = [ids[targetIndex], ids[index]];
    setExBusy(true);
    try {
      await reorderPrescribedExercises(
        { accessToken, academyId: activeAcademyId },
        planId,
        dayId,
        ids,
      );
      await loadPlanEditor(planId);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível reordenar exercícios.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setExBusy(false);
    }
  }

  async function handleDeleteExercise(
    planId: string,
    dayId: string,
    prescribedExerciseId: string,
  ) {
    if (!accessToken || !activeAcademyId || exBusy) {
      return;
    }
    setExBusy(true);
    try {
      await deletePrescribedExercise(
        { accessToken, academyId: activeAcademyId },
        planId,
        dayId,
        prescribedExerciseId,
      );
      await loadPlanEditor(planId);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível remover o exercício.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setExBusy(false);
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
        setFeedback({ variant: 'success', message: 'Ficha liberada ao aluno!' });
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
          1) Crie o rascunho · 2) Clique em <strong>Montar treinos</strong> para adicionar divisões (A, B, C) e exercícios do catálogo · 3) Clique em <strong>Liberar</strong>.
        </p>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {isLoading ? (
        <LoadingState message="Carregando alunos e catálogo..." />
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
                onChange={(e) => {
                  setSelectedStudentId(e.target.value);
                  setOpenPlanId(null);
                }}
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

          <section
            aria-label="Templates prontos de ficha"
            className="space-y-2 rounded-2xl border border-border-default bg-surface p-4 shadow-sm"
          >
            <p className="text-xs font-semibold tracking-wide text-ink-muted uppercase">
              Templates prontos (1 clique)
            </p>
            <div className="grid gap-2 sm:grid-cols-3">
              {WORKOUT_PLAN_TEMPLATES.map((tpl) => (
                <button
                  key={tpl.id}
                  type="button"
                  disabled={Boolean(templateBusyId)}
                  onClick={() => void handleApplyTemplate(tpl)}
                  className="rounded-xl border border-border-default bg-canvas p-3 text-left transition hover:border-brand hover:bg-brand-soft disabled:opacity-50"
                >
                  <p className="text-sm font-semibold text-ink">{tpl.name}</p>
                  <p className="mt-0.5 text-xs text-ink-muted">
                    {templateBusyId === tpl.id ? 'Montando ficha...' : tpl.description}
                  </p>
                </button>
              ))}
            </div>
          </section>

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
                  placeholder="Ex.: Hipertrofia ABC"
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
                  placeholder="Ex.: Ganho de massa"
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
            <ul className="space-y-4">
              {plans.map((plan) => {
                const meta = PLAN_STATUS_META[plan.status];
                const isOpen = openPlanId === plan.id;
                const isEditable = plan.status === 'DRAFT';
                return (
                  <li
                    key={plan.id}
                    className="space-y-4 rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
                  >
                    <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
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
                        <Button
                          size="sm"
                          variant={isOpen ? 'primary' : 'secondary'}
                          onClick={() => {
                            if (isOpen) {
                              setOpenPlanId(null);
                            } else {
                              setOpenPlanId(plan.id);
                              void loadPlanEditor(plan.id);
                            }
                          }}
                        >
                          {isOpen ? 'Fechar treinos' : 'Montar treinos'}
                        </Button>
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
                    </div>

                    {isOpen && (
                      <div className="space-y-4 rounded-xl border border-border-default bg-canvas p-4">
                        <h4 className="text-sm font-semibold text-ink">
                          Divisões de treino e exercícios prescritos
                        </h4>

                        {isEditable && (
                          <form
                            onSubmit={(e) => void handleAddDay(e, plan.id)}
                            className="flex flex-col gap-2 sm:flex-row sm:items-end"
                          >
                            <div className="w-full sm:w-28">
                              <FormField id={`day-code-${plan.id}`} label="Código">
                                <input
                                  id={`day-code-${plan.id}`}
                                  type="text"
                                  maxLength={16}
                                  placeholder="A"
                                  value={dayCode}
                                  onChange={(e) => setDayCode(e.target.value)}
                                  className={inputClasses(false)}
                                />
                              </FormField>
                            </div>
                            <div className="flex-1">
                              <FormField id={`day-title-${plan.id}`} label="Título da divisão" required>
                                <input
                                  id={`day-title-${plan.id}`}
                                  type="text"
                                  maxLength={120}
                                  placeholder="Ex.: Peito e Tríceps"
                                  value={dayTitle}
                                  onChange={(e) => setDayTitle(e.target.value)}
                                  className={inputClasses(false)}
                                />
                              </FormField>
                            </div>
                            <Button type="submit" size="sm" disabled={dayBusy}>
                              + Divisão
                            </Button>
                          </form>
                        )}

                        {editorLoading ? (
                          <LoadingState message="Carregando divisões..." />
                        ) : days.length === 0 ? (
                          <p className="text-xs text-ink-muted">
                            Nenhuma divisão cadastrada ainda. Adicione pelo menos uma (ex.: A — Peito e Tríceps) para poder liberar a ficha.
                          </p>
                        ) : (
                          <ul className="space-y-3">
                            {days.map((day) => {
                              const dayExercises = exercisesByDay[day.id] ?? [];
                              const isAddingHere = activeDayForAdd === day.id;
                              return (
                                <li
                                  key={day.id}
                                  className="space-y-3 rounded-lg border border-border-default bg-surface p-4"
                                >
                                  <div className="flex flex-wrap items-center justify-between gap-2">
                                    <div className="flex items-center gap-2">
                                      <Badge variant="brand">{day.divisionCode}</Badge>
                                      <span className="text-sm font-semibold text-ink">
                                        {day.title}
                                      </span>
                                    </div>
                                    {isEditable && (
                                      <div className="flex gap-2">
                                        <Button
                                          size="sm"
                                          variant="secondary"
                                          onClick={() =>
                                            setActiveDayForAdd((prev) =>
                                              prev === day.id ? null : day.id,
                                            )
                                          }
                                        >
                                          {isAddingHere ? 'Fechar' : '+ Exercício'}
                                        </Button>
                                        <Button
                                          size="sm"
                                          variant="ghost"
                                          disabled={dayBusy}
                                          onClick={() =>
                                            void handleDeleteDay(plan.id, day.id)
                                          }
                                        >
                                          Remover divisão
                                        </Button>
                                      </div>
                                    )}
                                  </div>

                                  {isEditable && isAddingHere && (
                                    <form
                                      onSubmit={(e) =>
                                        void handleAddExercise(e, plan.id, day.id)
                                      }
                                      className="grid gap-3 rounded-lg border border-border-default bg-canvas p-3 sm:grid-cols-4"
                                    >
                                      <div className="sm:col-span-4">
                                        <FormField
                                          id={`ex-search-${day.id}`}
                                          label="Filtrar catálogo de exercícios"
                                        >
                                          <input
                                            id={`ex-search-${day.id}`}
                                            type="search"
                                            placeholder="Digite para filtrar a lista abaixo..."
                                            value={exerciseSearch}
                                            onChange={(e) =>
                                              setExerciseSearch(e.target.value)
                                            }
                                            className={inputClasses(false)}
                                          />
                                        </FormField>
                                      </div>

                                      <div className="sm:col-span-4">
                                        <FormField
                                          id={`ex-select-${day.id}`}
                                          label="Escolher exercício do catálogo"
                                          required
                                        >
                                          <select
                                            id={`ex-select-${day.id}`}
                                            value={selectedExerciseId}
                                            onChange={(e) =>
                                              setSelectedExerciseId(e.target.value)
                                            }
                                            className={inputClasses(false)}
                                          >
                                            {filteredCatalog.map((ex) => {
                                              const mg = formatMuscleGroup(ex.muscleGroup);
                                              return (
                                                <option key={ex.id} value={ex.id}>
                                                  {ex.name}
                                                  {mg ? ` (${mg})` : ''}
                                                  {ex.origin === 'CUSTOM'
                                                    ? ' · Personalizado'
                                                    : ''}
                                                </option>
                                              );
                                            })}
                                          </select>
                                        </FormField>
                                      </div>

                                      <FormField id={`ex-sets-${day.id}`} label="Séries" required>
                                        <input
                                          id={`ex-sets-${day.id}`}
                                          type="number"
                                          min={1}
                                          max={50}
                                          value={setsInput}
                                          onChange={(e) => setSetsInput(e.target.value)}
                                          className={inputClasses(false)}
                                        />
                                      </FormField>

                                      <FormField id={`ex-reps-${day.id}`} label="Repetições" required>
                                        <input
                                          id={`ex-reps-${day.id}`}
                                          type="text"
                                          placeholder="10-12"
                                          value={repsInput}
                                          onChange={(e) => setRepsInput(e.target.value)}
                                          className={inputClasses(false)}
                                        />
                                      </FormField>

                                      <FormField id={`ex-load-${day.id}`} label="Carga kg">
                                        <input
                                          id={`ex-load-${day.id}`}
                                          type="number"
                                          step="0.5"
                                          min={0}
                                          placeholder="Opcional"
                                          value={loadInput}
                                          onChange={(e) => setLoadInput(e.target.value)}
                                          className={inputClasses(false)}
                                        />
                                      </FormField>

                                      <FormField id={`ex-rest-${day.id}`} label="Descanso (s)">
                                        <input
                                          id={`ex-rest-${day.id}`}
                                          type="number"
                                          min={0}
                                          max={600}
                                          value={restInput}
                                          onChange={(e) => setRestInput(e.target.value)}
                                          className={inputClasses(false)}
                                        />
                                      </FormField>

                                      <div className="sm:col-span-4">
                                        <FormField
                                          id={`ex-notes-${day.id}`}
                                          label="Observações (opcional)"
                                        >
                                          <input
                                            id={`ex-notes-${day.id}`}
                                            type="text"
                                            maxLength={500}
                                            value={prescribedNotes}
                                            onChange={(e) =>
                                              setPrescribedNotes(e.target.value)
                                            }
                                            className={inputClasses(false)}
                                          />
                                        </FormField>
                                      </div>

                                      <div className="flex justify-end sm:col-span-4">
                                        <Button
                                          type="submit"
                                          size="sm"
                                          disabled={exBusy || !selectedExerciseId}
                                        >
                                          {exBusy ? 'Adicionando...' : 'Adicionar ao treino'}
                                        </Button>
                                      </div>
                                    </form>
                                  )}

                                  {dayExercises.length === 0 ? (
                                    <p className="text-xs text-ink-subtle">
                                      Nenhum exercício nesta divisão ainda.
                                    </p>
                                  ) : (
                                    <ul className="divide-y divide-border-default">
                                      {dayExercises.map((pe, idx) => {
                                        const isEditing = editingPeId === pe.id;
                                        return (
                                          <li key={pe.id} className="space-y-2 py-2.5 text-sm">
                                            <div className="flex flex-wrap items-center justify-between gap-2">
                                              <div>
                                                <span className="font-medium text-ink">
                                                  {pe.position}. {pe.exercise.name}
                                                </span>{' '}
                                                <span className="text-xs text-ink-muted">
                                                  — {pe.sets}x{pe.reps}
                                                  {pe.suggestedLoadKg !== null
                                                    ? ` · ${pe.suggestedLoadKg} kg`
                                                    : ''}
                                                  {pe.restSeconds !== null
                                                    ? ` · ${pe.restSeconds}s desc.`
                                                    : ''}
                                                </span>
                                              </div>
                                              {isEditable && (
                                                <div className="flex flex-wrap gap-1">
                                                  <Button
                                                    size="sm"
                                                    variant="ghost"
                                                    aria-label={`Subir ${pe.exercise.name}`}
                                                    disabled={exBusy || idx === 0}
                                                    onClick={() =>
                                                      void handleMoveExercise(
                                                        plan.id,
                                                        day.id,
                                                        dayExercises,
                                                        idx,
                                                        -1,
                                                      )
                                                    }
                                                  >
                                                    ↑
                                                  </Button>
                                                  <Button
                                                    size="sm"
                                                    variant="ghost"
                                                    aria-label={`Descer ${pe.exercise.name}`}
                                                    disabled={
                                                      exBusy ||
                                                      idx === dayExercises.length - 1
                                                    }
                                                    onClick={() =>
                                                      void handleMoveExercise(
                                                        plan.id,
                                                        day.id,
                                                        dayExercises,
                                                        idx,
                                                        1,
                                                      )
                                                    }
                                                  >
                                                    ↓
                                                  </Button>
                                                  <Button
                                                    size="sm"
                                                    variant="secondary"
                                                    disabled={exBusy}
                                                    onClick={() => {
                                                      if (isEditing) {
                                                        setEditingPeId(null);
                                                      } else {
                                                        setEditingPeId(pe.id);
                                                        setEditSets(String(pe.sets));
                                                        setEditReps(pe.reps);
                                                        setEditLoad(
                                                          pe.suggestedLoadKg !== null
                                                            ? String(pe.suggestedLoadKg)
                                                            : '',
                                                        );
                                                        setEditRest(
                                                          pe.restSeconds !== null
                                                            ? String(pe.restSeconds)
                                                            : '',
                                                        );
                                                      }
                                                    }}
                                                  >
                                                    {isEditing ? 'Fechar' : 'Editar'}
                                                  </Button>
                                                  <Button
                                                    size="sm"
                                                    variant="ghost"
                                                    disabled={exBusy}
                                                    onClick={() =>
                                                      void handleDeleteExercise(
                                                        plan.id,
                                                        day.id,
                                                        pe.id,
                                                      )
                                                    }
                                                  >
                                                    Remover
                                                  </Button>
                                                </div>
                                              )}
                                            </div>

                                            {isEditable && isEditing && (
                                              <div className="grid gap-2 rounded-lg bg-canvas p-2.5 sm:grid-cols-5">
                                                <input
                                                  type="number"
                                                  min={1}
                                                  max={50}
                                                  aria-label="Séries"
                                                  value={editSets}
                                                  onChange={(e) => setEditSets(e.target.value)}
                                                  className={inputClasses(false, 'mt-0')}
                                                />
                                                <input
                                                  type="text"
                                                  aria-label="Repetições"
                                                  value={editReps}
                                                  onChange={(e) => setEditReps(e.target.value)}
                                                  className={inputClasses(false, 'mt-0')}
                                                />
                                                <input
                                                  type="number"
                                                  step="0.5"
                                                  min={0}
                                                  aria-label="Carga kg"
                                                  placeholder="kg"
                                                  value={editLoad}
                                                  onChange={(e) => setEditLoad(e.target.value)}
                                                  className={inputClasses(false, 'mt-0')}
                                                />
                                                <input
                                                  type="number"
                                                  min={0}
                                                  max={600}
                                                  aria-label="Descanso (s)"
                                                  placeholder="desc. s"
                                                  value={editRest}
                                                  onChange={(e) => setEditRest(e.target.value)}
                                                  className={inputClasses(false, 'mt-0')}
                                                />
                                                <Button
                                                  size="sm"
                                                  disabled={exBusy}
                                                  onClick={() =>
                                                    void handleSaveEditExercise(
                                                      plan.id,
                                                      day.id,
                                                      pe,
                                                    )
                                                  }
                                                >
                                                  Salvar
                                                </Button>
                                              </div>
                                            )}
                                          </li>
                                        );
                                      })}
                                    </ul>
                                  )}
                                </li>
                              );
                            })}
                          </ul>
                        )}
                      </div>
                    )}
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
