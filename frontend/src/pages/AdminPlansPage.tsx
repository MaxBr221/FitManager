import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  createPlan,
  deactivatePlan,
  listPlans,
  reactivatePlan,
  updatePlan,
} from '../admin/api.ts';
import { formatPlanLimit, formatPriceBrl } from '../admin/format.ts';
import type { PlanResponse, SavePlanPayload } from '../admin/types.ts';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { ROUTES } from '../auth/authorization.ts';
import { Badge } from '../components/ui/Badge.tsx';
import { Breadcrumbs } from '../components/ui/Breadcrumbs.tsx';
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

type ActiveFilter = 'all' | 'active' | 'inactive';

interface PlanFormState {
  code: string;
  name: string;
  description: string;
  monthlyPriceBrl: string;
  maxActiveStudents: string;
  maxActiveProfessionals: string;
  maxCustomExercises: string;
}

const EMPTY_FORM: PlanFormState = {
  code: '',
  name: '',
  description: '',
  monthlyPriceBrl: '0,00',
  maxActiveStudents: '',
  maxActiveProfessionals: '',
  maxCustomExercises: '',
};

const PLAN_FIELDS = [
  'code',
  'name',
  'description',
  'monthlyPriceBrl',
  'maxActiveStudents',
  'maxActiveProfessionals',
  'maxCustomExercises',
] as const;

function parsePriceInput(raw: string): number | null {
  const normalized = raw.trim().replace(',', '.');
  if (!/^\d+(\.\d{1,2})?$/.test(normalized)) {
    return null;
  }
  const value = Number(normalized);
  return Number.isFinite(value) && value >= 0 && value <= 99999999.99 ? value : null;
}

function parseOptionalLimit(raw: string): { valid: boolean; value: number | null } {
  const trimmed = raw.trim();
  if (!trimmed) {
    return { valid: true, value: null };
  }
  if (!/^\d+$/.test(trimmed)) {
    return { valid: false, value: null };
  }
  const parsed = Number(trimmed);
  return Number.isSafeInteger(parsed) && parsed >= 0 && parsed <= 2147483647
    ? { valid: true, value: parsed }
    : { valid: false, value: null };
}

export function AdminPlansPage() {
  const { accessToken, clearSession } = useAuth();

  const [filter, setFilter] = useState<ActiveFilter>('all');
  const [plans, setPlans] = useState<PlanResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [listError, setListError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingPlan, setEditingPlan] = useState<PlanResponse | null>(null);
  const [form, setForm] = useState<PlanFormState>(EMPTY_FORM);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  const [busyPlanId, setBusyPlanId] = useState<string | null>(null);
  const [confirmToggleId, setConfirmToggleId] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);

  const activeFilterValue = filter === 'all' ? null : filter === 'active';

  const handleUnauthorizedOrError = useCallback(
    (error: unknown, fallback: string): string | null => {
      if (isAbortError(error)) {
        return null;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        return null;
      }
      return error instanceof ApiError ? error.message : fallback;
    },
    [clearSession],
  );

  useEffect(() => {
    if (!accessToken) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);
    setListError(null);

    listPlans({ accessToken, signal: controller.signal }, activeFilterValue)
      .then((items) => {
        if (!controller.signal.aborted) {
          setPlans(items);
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar os planos SaaS.',
        );
        if (message && !controller.signal.aborted) {
          setListError(message);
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
  }, [accessToken, activeFilterValue, handleUnauthorizedOrError, reloadKey]);

  function openCreateForm() {
    setEditingPlan(null);
    setForm(EMPTY_FORM);
    setFieldErrors({});
    setFormError(null);
    setIsFormOpen(true);
  }

  function openEditForm(plan: PlanResponse) {
    setEditingPlan(plan);
    setForm({
      code: plan.code,
      name: plan.name,
      description: plan.description ?? '',
      monthlyPriceBrl: plan.monthlyPriceBrl.toFixed(2).replace('.', ','),
      maxActiveStudents:
        plan.maxActiveStudents === null ? '' : String(plan.maxActiveStudents),
      maxActiveProfessionals:
        plan.maxActiveProfessionals === null
          ? ''
          : String(plan.maxActiveProfessionals),
      maxCustomExercises:
        plan.maxCustomExercises === null ? '' : String(plan.maxCustomExercises),
    });
    setFieldErrors({});
    setFormError(null);
    setIsFormOpen(true);
  }

  function closeForm() {
    setIsFormOpen(false);
    setEditingPlan(null);
    setFieldErrors({});
    setFormError(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || isSaving) {
      return;
    }

    const errors: Record<string, string> = {};
    const code = form.code.trim().toUpperCase();
    const name = form.name.trim();
    const description = form.description.trim();
    const price = parsePriceInput(form.monthlyPriceBrl);
    const students = parseOptionalLimit(form.maxActiveStudents);
    const pros = parseOptionalLimit(form.maxActiveProfessionals);
    const exercises = parseOptionalLimit(form.maxCustomExercises);

    if (!code) {
      errors.code = 'Código do plano é obrigatório.';
    } else if (!/^[A-Z0-9][A-Z0-9_-]*$/.test(code)) {
      errors.code = 'Use apenas letras, números, "_" ou "-".';
    }
    if (!name) {
      errors.name = 'Nome do plano é obrigatório.';
    }
    if (price === null) {
      errors.monthlyPriceBrl = 'Informe um valor válido em R$ (ex.: 99,90).';
    }
    if (!students.valid) {
      errors.maxActiveStudents = 'Informe um número inteiro ≥ 0 ou deixe vazio.';
    }
    if (!pros.valid) {
      errors.maxActiveProfessionals = 'Informe um número inteiro ≥ 0 ou deixe vazio.';
    }
    if (!exercises.valid) {
      errors.maxCustomExercises = 'Informe um número inteiro ≥ 0 ou deixe vazio.';
    }

    if (Object.keys(errors).length > 0 || price === null) {
      setFieldErrors(errors);
      setFormError(null);
      return;
    }

    const payload: SavePlanPayload = {
      code,
      name,
      description: description || null,
      monthlyPriceBrl: price,
      maxActiveStudents: students.value,
      maxActiveProfessionals: pros.value,
      maxCustomExercises: exercises.value,
    };

    setIsSaving(true);
    setFieldErrors({});
    setFormError(null);
    setFeedback(null);

    try {
      const saved = editingPlan
        ? await updatePlan({ accessToken }, editingPlan.id, payload)
        : await createPlan({ accessToken }, payload);
      closeForm();
      setFeedback({
        variant: 'success',
        message: editingPlan
          ? `Plano "${saved.name}" atualizado com sucesso.`
          : `Plano "${saved.name}" cadastrado com sucesso.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const mapped = extractFieldErrors(error);
      if (Object.keys(mapped).length > 0) {
        const known: Record<string, string> = {};
        const unknown: string[] = [];
        for (const [key, val] of Object.entries(mapped)) {
          if ((PLAN_FIELDS as readonly string[]).includes(key)) {
            known[key] = val;
          } else {
            unknown.push(val);
          }
        }
        setFieldErrors(known);
        setFormError(unknown.length > 0 ? unknown.join(' ') : null);
      } else {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível salvar o plano.',
        );
        if (message) {
          setFormError(message);
        }
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleToggleActive(plan: PlanResponse) {
    if (!accessToken || busyPlanId) {
      return;
    }
    setBusyPlanId(plan.id);
    setConfirmToggleId(null);
    setFeedback(null);
    try {
      const updated = plan.active
        ? await deactivatePlan({ accessToken }, plan.id)
        : await reactivatePlan({ accessToken }, plan.id);
      setFeedback({
        variant: 'success',
        message: updated.active
          ? `Plano "${updated.name}" reativado.`
          : `Plano "${updated.name}" desativado. Academias existentes foram preservadas.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível alterar o status do plano.',
      );
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyPlanId(null);
    }
  }

  return (
    <section className="mx-auto max-w-6xl space-y-6">
      <Breadcrumbs
        items={[
          { label: 'Visão geral', to: ROUTES.admin },
          { label: 'Planos' },
        ]}
      />

      <header className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">
            Planos e limites
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Defina faixas comerciais e limites operacionais de alunos, profissionais e exercícios personalizados.
          </p>
        </div>
        <Button onClick={openCreateForm}>Novo plano</Button>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {isFormOpen && (
        <section
          aria-labelledby="plan-form-heading"
          className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
        >
          <div className="mb-4 flex items-center justify-between gap-2">
            <h2 id="plan-form-heading" className="text-lg font-semibold text-ink">
              {editingPlan ? 'Editar plano' : 'Cadastrar novo plano'}
            </h2>
            <Button variant="ghost" size="sm" onClick={closeForm}>
              Cancelar
            </Button>
          </div>

          <form onSubmit={handleSubmit} noValidate className="space-y-4">
            {formError && <FormAlert variant="error">{formError}</FormAlert>}

            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              <FormField
                id="plan-code"
                label="Código"
                required
                hint="Ex.: STARTER, PRO"
                error={fieldErrors.code}
              >
                <input
                  id="plan-code"
                  type="text"
                  maxLength={40}
                  value={form.code}
                  onChange={(e) => {
                    setForm((prev) => ({ ...prev, code: e.target.value }));
                    setFieldErrors((prev) => ({ ...prev, code: '' }));
                  }}
                  aria-required="true"
                  aria-invalid={Boolean(fieldErrors.code)}
                  aria-describedby={buildDescribedBy(
                    'plan-code-hint',
                    fieldErrors.code && 'plan-code-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.code))}
                />
              </FormField>

              <FormField
                id="plan-name"
                label="Nome do plano"
                required
                error={fieldErrors.name}
              >
                <input
                  id="plan-name"
                  type="text"
                  maxLength={120}
                  value={form.name}
                  onChange={(e) => {
                    setForm((prev) => ({ ...prev, name: e.target.value }));
                    setFieldErrors((prev) => ({ ...prev, name: '' }));
                  }}
                  aria-required="true"
                  aria-invalid={Boolean(fieldErrors.name)}
                  aria-describedby={buildDescribedBy(
                    fieldErrors.name && 'plan-name-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.name))}
                />
              </FormField>

              <FormField
                id="plan-price"
                label="Valor mensal (R$)"
                required
                error={fieldErrors.monthlyPriceBrl}
              >
                <input
                  id="plan-price"
                  type="text"
                  inputMode="decimal"
                  value={form.monthlyPriceBrl}
                  onChange={(e) => {
                    setForm((prev) => ({
                      ...prev,
                      monthlyPriceBrl: e.target.value,
                    }));
                    setFieldErrors((prev) => ({ ...prev, monthlyPriceBrl: '' }));
                  }}
                  aria-required="true"
                  aria-invalid={Boolean(fieldErrors.monthlyPriceBrl)}
                  aria-describedby={buildDescribedBy(
                    fieldErrors.monthlyPriceBrl && 'plan-price-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.monthlyPriceBrl))}
                />
              </FormField>

              <FormField
                id="plan-max-students"
                label="Máx. alunos ativos"
                hint="Vazio = ilimitado"
                error={fieldErrors.maxActiveStudents}
              >
                <input
                  id="plan-max-students"
                  type="text"
                  inputMode="numeric"
                  value={form.maxActiveStudents}
                  onChange={(e) => {
                    setForm((prev) => ({
                      ...prev,
                      maxActiveStudents: e.target.value,
                    }));
                    setFieldErrors((prev) => ({ ...prev, maxActiveStudents: '' }));
                  }}
                  aria-invalid={Boolean(fieldErrors.maxActiveStudents)}
                  aria-describedby={buildDescribedBy(
                    'plan-max-students-hint',
                    fieldErrors.maxActiveStudents && 'plan-max-students-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.maxActiveStudents))}
                />
              </FormField>

              <FormField
                id="plan-max-pros"
                label="Máx. profissionais ativos"
                hint="Vazio = ilimitado"
                error={fieldErrors.maxActiveProfessionals}
              >
                <input
                  id="plan-max-pros"
                  type="text"
                  inputMode="numeric"
                  value={form.maxActiveProfessionals}
                  onChange={(e) => {
                    setForm((prev) => ({
                      ...prev,
                      maxActiveProfessionals: e.target.value,
                    }));
                    setFieldErrors((prev) => ({
                      ...prev,
                      maxActiveProfessionals: '',
                    }));
                  }}
                  aria-invalid={Boolean(fieldErrors.maxActiveProfessionals)}
                  aria-describedby={buildDescribedBy(
                    'plan-max-pros-hint',
                    fieldErrors.maxActiveProfessionals && 'plan-max-pros-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.maxActiveProfessionals))}
                />
              </FormField>

              <FormField
                id="plan-max-exercises"
                label="Máx. exercícios personalizados"
                hint="Vazio = ilimitado"
                error={fieldErrors.maxCustomExercises}
              >
                <input
                  id="plan-max-exercises"
                  type="text"
                  inputMode="numeric"
                  value={form.maxCustomExercises}
                  onChange={(e) => {
                    setForm((prev) => ({
                      ...prev,
                      maxCustomExercises: e.target.value,
                    }));
                    setFieldErrors((prev) => ({ ...prev, maxCustomExercises: '' }));
                  }}
                  aria-invalid={Boolean(fieldErrors.maxCustomExercises)}
                  aria-describedby={buildDescribedBy(
                    'plan-max-exercises-hint',
                    fieldErrors.maxCustomExercises && 'plan-max-exercises-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.maxCustomExercises))}
                />
              </FormField>

              <FormField
                id="plan-description"
                label="Descrição"
                error={fieldErrors.description}
                className="sm:col-span-2 lg:col-span-3"
              >
                <textarea
                  id="plan-description"
                  rows={2}
                  maxLength={500}
                  value={form.description}
                  onChange={(e) => {
                    setForm((prev) => ({ ...prev, description: e.target.value }));
                    setFieldErrors((prev) => ({ ...prev, description: '' }));
                  }}
                  aria-invalid={Boolean(fieldErrors.description)}
                  aria-describedby={buildDescribedBy(
                    fieldErrors.description && 'plan-description-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.description))}
                />
              </FormField>
            </div>

            <div className="flex flex-wrap justify-end gap-2">
              <Button variant="secondary" onClick={closeForm}>
                Fechar
              </Button>
              <Button type="submit" disabled={isSaving}>
                {isSaving
                  ? 'Salvando...'
                  : editingPlan
                    ? 'Salvar alterações'
                    : 'Cadastrar plano'}
              </Button>
            </div>
          </form>
        </section>
      )}

      <div className="flex flex-wrap gap-2" role="group" aria-label="Filtrar planos por status">
        {(
          [
            { key: 'all', label: 'Todos' },
            { key: 'active', label: 'Ativos' },
            { key: 'inactive', label: 'Inativos' },
          ] as const
        ).map((item) => (
          <Button
            key={item.key}
            size="sm"
            variant={filter === item.key ? 'primary' : 'secondary'}
            aria-pressed={filter === item.key}
            onClick={() => setFilter(item.key)}
          >
            {item.label}
          </Button>
        ))}
      </div>

      {isLoading ? (
        <LoadingState message="Carregando planos..." />
      ) : listError ? (
        <ErrorState
          message={listError}
          onRetry={() => setReloadKey((prev) => prev + 1)}
          retryAriaLabel="Tentar carregar planos novamente"
        />
      ) : plans.length === 0 ? (
        <EmptyState
          title="Nenhum plano encontrado"
          description="Ajuste o filtro ou cadastre um novo plano SaaS."
        />
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {plans.map((plan) => (
            <article
              key={plan.id}
              className="flex flex-col justify-between gap-4 rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
            >
              <div className="space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="text-lg font-bold text-ink">{plan.name}</h2>
                    <Badge variant="neutral">{plan.code}</Badge>
                  </div>
                  <Badge variant={plan.active ? 'success' : 'danger'}>
                    {plan.active ? 'Ativo' : 'Inativo'}
                  </Badge>
                </div>
                <p className="text-2xl font-bold text-ink">
                  {formatPriceBrl(plan.monthlyPriceBrl)}
                  <span className="ml-1 text-xs font-medium text-ink-subtle">/mês</span>
                </p>
                {plan.description && (
                  <p className="break-words text-sm text-ink-muted">{plan.description}</p>
                )}
                <dl className="grid grid-cols-3 gap-2 rounded-xl border border-border-default bg-canvas p-3 text-center text-xs">
                  <div>
                    <dt className="text-ink-subtle">Alunos</dt>
                    <dd className="mt-0.5 text-sm font-bold text-ink">
                      {formatPlanLimit(plan.maxActiveStudents)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-ink-subtle">Profissionais</dt>
                    <dd className="mt-0.5 text-sm font-bold text-ink">
                      {formatPlanLimit(plan.maxActiveProfessionals)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-ink-subtle">Exercícios</dt>
                    <dd className="mt-0.5 text-sm font-bold text-ink">
                      {formatPlanLimit(plan.maxCustomExercises)}
                    </dd>
                  </div>
                </dl>
              </div>

              <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border-default pt-3">
                <Button
                  size="sm"
                  variant="secondary"
                  onClick={() => openEditForm(plan)}
                >
                  Editar
                </Button>
                {confirmToggleId === plan.id ? (
                  <>
                    <Button
                      size="sm"
                      variant={plan.active ? 'danger' : 'primary'}
                      disabled={busyPlanId === plan.id}
                      onClick={() => handleToggleActive(plan)}
                    >
                      {plan.active
                        ? 'Confirmar desativação'
                        : 'Confirmar reativação'}
                    </Button>
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={() => setConfirmToggleId(null)}
                    >
                      Cancelar
                    </Button>
                  </>
                ) : (
                  <Button
                    size="sm"
                    variant={plan.active ? 'ghost' : 'secondary'}
                    disabled={busyPlanId === plan.id}
                    onClick={() => setConfirmToggleId(plan.id)}
                  >
                    {plan.active ? 'Desativar' : 'Reativar'}
                  </Button>
                )}
              </div>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}
