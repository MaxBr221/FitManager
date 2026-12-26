import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import {
  createStandardExercise,
  deactivateStandardExercise,
  listStandardExercises,
  reactivateStandardExercise,
  updateStandardExercise,
  updateStandardExerciseVideo,
} from '../admin/api.ts';
import { EQUIPMENT_OPTIONS, MUSCLE_GROUP_OPTIONS } from '../admin/format.ts';
import type {
  SaveStandardExercisePayload,
  StandardExerciseResponse,
} from '../admin/types.ts';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { ROUTES } from '../auth/authorization.ts';
import { ExerciseVideoAssetsPanel } from '../components/admin/ExerciseVideoAssetsPanel.tsx';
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
import { formatEquipment, formatMuscleGroup } from '../student/format.ts';
import type { Equipment, MuscleGroup } from '../student/types.ts';

type ActiveFilter = 'all' | 'active' | 'inactive';

interface ExerciseFormState {
  name: string;
  muscleGroup: MuscleGroup | '';
  equipment: Equipment | '';
  description: string;
  videoUrl: string;
}

const EMPTY_FORM: ExerciseFormState = {
  name: '',
  muscleGroup: '',
  equipment: '',
  description: '',
  videoUrl: '',
};

const EXERCISE_FORM_FIELDS = [
  'name',
  'muscleGroup',
  'equipment',
  'description',
  'videoUrl',
] as const;

export function AdminExercisesPage() {
  const { accessToken, clearSession } = useAuth();

  const [filter, setFilter] = useState<ActiveFilter>('all');
  const [searchTerm, setSearchTerm] = useState('');
  const [exercises, setExercises] = useState<StandardExerciseResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [listError, setListError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingExercise, setEditingExercise] =
    useState<StandardExerciseResponse | null>(null);
  const [form, setForm] = useState<ExerciseFormState>(EMPTY_FORM);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  const [videoEditingId, setVideoEditingId] = useState<string | null>(null);
  const [videoAssetsOpenId, setVideoAssetsOpenId] = useState<string | null>(null);
  const [videoInput, setVideoInput] = useState('');
  const [videoError, setVideoError] = useState<string | null>(null);
  const [busyExerciseId, setBusyExerciseId] = useState<string | null>(null);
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

    listStandardExercises(
      { accessToken, signal: controller.signal },
      activeFilterValue,
    )
      .then((items) => {
        if (!controller.signal.aborted) {
          setExercises(items);
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar a biblioteca padrão.',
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

  const filteredExercises = useMemo(() => {
    const query = searchTerm.trim().toLocaleLowerCase('pt-BR');
    if (!query) {
      return exercises;
    }
    return exercises.filter((item) => {
      const groupLabel = formatMuscleGroup(item.muscleGroup) ?? '';
      const eqLabel = formatEquipment(item.equipment) ?? '';
      return (
        item.name.toLocaleLowerCase('pt-BR').includes(query) ||
        groupLabel.toLocaleLowerCase('pt-BR').includes(query) ||
        eqLabel.toLocaleLowerCase('pt-BR').includes(query)
      );
    });
  }, [exercises, searchTerm]);

  function openCreateForm() {
    setEditingExercise(null);
    setForm(EMPTY_FORM);
    setFieldErrors({});
    setFormError(null);
    setIsFormOpen(true);
  }

  function openEditForm(exercise: StandardExerciseResponse) {
    setEditingExercise(exercise);
    setForm({
      name: exercise.name,
      muscleGroup: exercise.muscleGroup ?? '',
      equipment: exercise.equipment ?? '',
      description: exercise.description ?? '',
      videoUrl: exercise.videoUrl ?? '',
    });
    setFieldErrors({});
    setFormError(null);
    setIsFormOpen(true);
  }

  function closeForm() {
    setIsFormOpen(false);
    setEditingExercise(null);
    setFieldErrors({});
    setFormError(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || isSaving) {
      return;
    }

    const name = form.name.trim();
    const description = form.description.trim();
    const videoUrl = form.videoUrl.trim();
    const errors: Record<string, string> = {};

    if (!name) {
      errors.name = 'Nome do exercício é obrigatório.';
    } else if (name.length > 120) {
      errors.name = 'Nome deve ter no máximo 120 caracteres.';
    }
    if (description.length > 1000) {
      errors.description = 'Descrição deve ter no máximo 1000 caracteres.';
    }
    if (videoUrl.length > 500) {
      errors.videoUrl = 'URL do vídeo deve ter no máximo 500 caracteres.';
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setFormError(null);
      return;
    }

    const payload: SaveStandardExercisePayload = {
      name,
      muscleGroup: form.muscleGroup || null,
      equipment: form.equipment || null,
      description: description || null,
      videoUrl: videoUrl || null,
    };

    setIsSaving(true);
    setFieldErrors({});
    setFormError(null);
    setFeedback(null);

    try {
      const saved = editingExercise
        ? await updateStandardExercise({ accessToken }, editingExercise.id, payload)
        : await createStandardExercise({ accessToken }, payload);

      closeForm();
      setFeedback({
        variant: 'success',
        message: editingExercise
          ? `Exercício "${saved.name}" atualizado com sucesso.`
          : `Exercício "${saved.name}" adicionado à biblioteca padrão.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const mapped = extractFieldErrors(error);
      if (Object.keys(mapped).length > 0) {
        const known: Record<string, string> = {};
        const unknown: string[] = [];
        for (const [key, val] of Object.entries(mapped)) {
          if ((EXERCISE_FORM_FIELDS as readonly string[]).includes(key)) {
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
          'Não foi possível salvar o exercício padrão.',
        );
        if (message) {
          setFormError(message);
        }
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleSaveVideo(exercise: StandardExerciseResponse) {
    if (!accessToken || busyExerciseId) {
      return;
    }
    setBusyExerciseId(exercise.id);
    setVideoError(null);
    setFeedback(null);
    try {
      const trimmed = videoInput.trim();
      await updateStandardExerciseVideo({ accessToken }, exercise.id, {
        videoUrl: trimmed || null,
      });
      setVideoEditingId(null);
      setFeedback({
        variant: 'success',
        message: trimmed
          ? `Vídeo de "${exercise.name}" atualizado.`
          : `Vídeo de "${exercise.name}" removido.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível atualizar a URL do vídeo.',
      );
      if (message) {
        setVideoError(message);
      }
    } finally {
      setBusyExerciseId(null);
    }
  }

  async function handleToggleActive(exercise: StandardExerciseResponse) {
    if (!accessToken || busyExerciseId) {
      return;
    }
    setBusyExerciseId(exercise.id);
    setConfirmToggleId(null);
    setFeedback(null);
    try {
      const updated = exercise.active
        ? await deactivateStandardExercise({ accessToken }, exercise.id)
        : await reactivateStandardExercise({ accessToken }, exercise.id);
      setFeedback({
        variant: 'success',
        message: updated.active
          ? `Exercício "${updated.name}" reativado.`
          : `Exercício "${updated.name}" desativado preservando fichas antigas.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível alterar o status do exercício.',
      );
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyExerciseId(null);
    }
  }

  return (
    <section className="mx-auto max-w-6xl space-y-6">
      <Breadcrumbs
        items={[
          { label: 'Visão geral', to: ROUTES.admin },
          { label: 'Biblioteca padrão' },
        ]}
      />

      <header className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">
            Biblioteca padrão
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Curadoria global de exercícios compartilhados com todas as academias.
          </p>
        </div>
        <Button onClick={openCreateForm}>Novo exercício padrão</Button>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {isFormOpen && (
        <section
          aria-labelledby="exercise-form-heading"
          className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
        >
          <div className="mb-4 flex items-center justify-between gap-2">
            <h2 id="exercise-form-heading" className="text-lg font-semibold text-ink">
              {editingExercise ? 'Editar exercício padrão' : 'Novo exercício padrão'}
            </h2>
            <Button variant="ghost" size="sm" onClick={closeForm}>
              Cancelar
            </Button>
          </div>

          <form onSubmit={handleSubmit} noValidate className="space-y-4">
            {formError && <FormAlert variant="error">{formError}</FormAlert>}

            <div className="grid gap-4 sm:grid-cols-2">
              <FormField
                id="exercise-name"
                label="Nome do exercício"
                required
                error={fieldErrors.name}
                className="sm:col-span-2"
              >
                <input
                  id="exercise-name"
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
                    fieldErrors.name && 'exercise-name-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.name))}
                />
              </FormField>

              <FormField
                id="exercise-muscle-group"
                label="Grupo muscular"
                error={fieldErrors.muscleGroup}
              >
                <select
                  id="exercise-muscle-group"
                  value={form.muscleGroup}
                  onChange={(e) => {
                    setForm((prev) => ({
                      ...prev,
                      muscleGroup: e.target.value as MuscleGroup | '',
                    }));
                    setFieldErrors((prev) => ({ ...prev, muscleGroup: '' }));
                  }}
                  aria-invalid={Boolean(fieldErrors.muscleGroup)}
                  aria-describedby={buildDescribedBy(
                    fieldErrors.muscleGroup && 'exercise-muscle-group-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.muscleGroup))}
                >
                  <option value="">Não especificado</option>
                  {MUSCLE_GROUP_OPTIONS.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </FormField>

              <FormField
                id="exercise-equipment"
                label="Equipamento"
                error={fieldErrors.equipment}
              >
                <select
                  id="exercise-equipment"
                  value={form.equipment}
                  onChange={(e) => {
                    setForm((prev) => ({
                      ...prev,
                      equipment: e.target.value as Equipment | '',
                    }));
                    setFieldErrors((prev) => ({ ...prev, equipment: '' }));
                  }}
                  aria-invalid={Boolean(fieldErrors.equipment)}
                  aria-describedby={buildDescribedBy(
                    fieldErrors.equipment && 'exercise-equipment-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.equipment))}
                >
                  <option value="">Não especificado</option>
                  {EQUIPMENT_OPTIONS.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </FormField>

              <FormField
                id="exercise-video"
                label="URL de vídeo demonstrativo (YouTube ou Vimeo)"
                hint="Opcional. Somente HTTPS de domínios confiáveis."
                error={fieldErrors.videoUrl}
                className="sm:col-span-2"
              >
                <input
                  id="exercise-video"
                  type="url"
                  maxLength={500}
                  value={form.videoUrl}
                  onChange={(e) => {
                    setForm((prev) => ({ ...prev, videoUrl: e.target.value }));
                    setFieldErrors((prev) => ({ ...prev, videoUrl: '' }));
                  }}
                  aria-invalid={Boolean(fieldErrors.videoUrl)}
                  aria-describedby={buildDescribedBy(
                    'exercise-video-hint',
                    fieldErrors.videoUrl && 'exercise-video-error',
                  )}
                  className={inputClasses(Boolean(fieldErrors.videoUrl))}
                />
              </FormField>

              <FormField
                id="exercise-description"
                label="Descrição"
                error={fieldErrors.description}
                className="sm:col-span-2"
              >
                <textarea
                  id="exercise-description"
                  rows={3}
                  maxLength={1000}
                  value={form.description}
                  onChange={(e) => {
                    setForm((prev) => ({ ...prev, description: e.target.value }));
                    setFieldErrors((prev) => ({ ...prev, description: '' }));
                  }}
                  aria-invalid={Boolean(fieldErrors.description)}
                  aria-describedby={buildDescribedBy(
                    fieldErrors.description && 'exercise-description-error',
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
                  : editingExercise
                    ? 'Salvar alterações'
                    : 'Cadastrar exercício'}
              </Button>
            </div>
          </form>
        </section>
      )}

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap gap-2" role="group" aria-label="Filtrar exercícios por status">
          {(
            [
              { key: 'all', label: 'Todos' },
              { key: 'active', label: 'Ativos' },
              { key: 'inactive', label: 'Inativos' },
            ] as const
          ).map((item) => (
            <Button
              key={item.key}
              variant={filter === item.key ? 'primary' : 'secondary'}
              size="sm"
              aria-pressed={filter === item.key}
              onClick={() => setFilter(item.key)}
            >
              {item.label}
            </Button>
          ))}
        </div>

        <div className="w-full sm:max-w-xs">
          <label htmlFor="exercise-search" className="sr-only">
            Buscar exercício na biblioteca padrão
          </label>
          <input
            id="exercise-search"
            type="search"
            placeholder="Buscar por nome, grupo ou equipamento"
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className={inputClasses(false, 'mt-0')}
          />
        </div>
      </div>

      {isLoading ? (
        <LoadingState message="Carregando biblioteca padrão..." />
      ) : listError ? (
        <ErrorState
          message={listError}
          onRetry={() => setReloadKey((prev) => prev + 1)}
          retryAriaLabel="Tentar carregar exercícios novamente"
        />
      ) : filteredExercises.length === 0 ? (
        <EmptyState
          title="Nenhum exercício encontrado"
          description="Ajuste a busca ou cadastre um novo exercício padrão."
        />
      ) : (
        <ul className="space-y-3">
          {filteredExercises.map((exercise) => {
            const groupLabel = formatMuscleGroup(exercise.muscleGroup);
            const eqLabel = formatEquipment(exercise.equipment);
            const isEditingVideo = videoEditingId === exercise.id;
            return (
              <li
                key={exercise.id}
                className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
              >
                <div className="flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
                  <div className="min-w-0 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="break-words text-base font-semibold text-ink">
                        {exercise.name}
                      </h2>
                      <Badge variant={exercise.active ? 'success' : 'danger'}>
                        {exercise.active ? 'Ativo' : 'Inativo'}
                      </Badge>
                      {groupLabel && <Badge variant="neutral">{groupLabel}</Badge>}
                      {eqLabel && <Badge variant="brand">{eqLabel}</Badge>}
                    </div>
                    {exercise.description && (
                      <p className="break-words whitespace-pre-line text-sm text-ink-muted">
                        {exercise.description}
                      </p>
                    )}
                    <p className="break-all text-xs text-ink-subtle">
                      Vídeo:{' '}
                      {exercise.videoUrl && exercise.videoUrl.startsWith('https://') ? (
                        <a
                          href={exercise.videoUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="font-medium text-brand underline hover:text-brand-hover"
                        >
                          {exercise.videoUrl}
                        </a>
                      ) : (
                        'Sem vídeo'
                      )}
                    </p>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <Button
                      size="sm"
                      variant="secondary"
                      onClick={() => openEditForm(exercise)}
                    >
                      Editar
                    </Button>
                    <Button
                      size="sm"
                      variant="secondary"
                      onClick={() => {
                        setVideoEditingId(exercise.id);
                        setVideoAssetsOpenId(null);
                        setVideoInput(exercise.videoUrl ?? '');
                        setVideoError(null);
                      }}
                    >
                      Vídeo
                    </Button>
                    <Button
                      size="sm"
                      variant={videoAssetsOpenId === exercise.id ? 'primary' : 'secondary'}
                      aria-expanded={videoAssetsOpenId === exercise.id}
                      aria-controls={`eva-panel-${exercise.id}`}
                      onClick={() => {
                        setVideoAssetsOpenId((prev) =>
                          prev === exercise.id ? null : exercise.id,
                        );
                        setVideoEditingId(null);
                        setVideoError(null);
                      }}
                    >
                      Vídeos externos
                    </Button>
                    {confirmToggleId === exercise.id ? (
                      <>
                        <Button
                          size="sm"
                          variant={exercise.active ? 'danger' : 'primary'}
                          disabled={busyExerciseId === exercise.id}
                          onClick={() => handleToggleActive(exercise)}
                        >
                          {exercise.active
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
                        variant={exercise.active ? 'ghost' : 'secondary'}
                        disabled={busyExerciseId === exercise.id}
                        onClick={() => setConfirmToggleId(exercise.id)}
                      >
                        {exercise.active ? 'Desativar' : 'Reativar'}
                      </Button>
                    )}
                  </div>
                </div>

                {isEditingVideo && (
                  <div className="mt-4 space-y-2 rounded-xl border border-border-default bg-canvas p-3">
                    <label
                      htmlFor={`video-url-${exercise.id}`}
                      className="block text-xs font-semibold text-ink"
                    >
                      Atualizar URL do vídeo (deixe em branco para remover)
                    </label>
                    {videoError && (
                      <FormAlert id={`video-error-${exercise.id}`} variant="error">
                        {videoError}
                      </FormAlert>
                    )}
                    <div className="flex flex-col gap-2 sm:flex-row">
                      <input
                        id={`video-url-${exercise.id}`}
                        type="url"
                        maxLength={500}
                        value={videoInput}
                        onChange={(e) => {
                          setVideoInput(e.target.value);
                          setVideoError(null);
                        }}
                        aria-invalid={Boolean(videoError)}
                        aria-describedby={buildDescribedBy(
                          videoError && `video-error-${exercise.id}`,
                        )}
                        className={inputClasses(Boolean(videoError), 'mt-0 flex-1')}
                      />
                      <Button
                        size="sm"
                        disabled={busyExerciseId === exercise.id}
                        onClick={() => handleSaveVideo(exercise)}
                      >
                        Salvar vídeo
                      </Button>
                      <Button
                        size="sm"
                        variant="ghost"
                        onClick={() => {
                          setVideoEditingId(null);
                          setVideoError(null);
                        }}
                      >
                        Cancelar
                      </Button>
                    </div>
                  </div>
                )}
                {videoAssetsOpenId === exercise.id && accessToken && (
                  <ExerciseVideoAssetsPanel
                    accessToken={accessToken}
                    exerciseId={exercise.id}
                    exerciseName={exercise.name}
                    onUnauthorized={clearSession}
                    onVideoUrlSynced={(videoUrl) =>
                      setExercises((prev) =>
                        prev.map((item) =>
                          item.id === exercise.id ? { ...item, videoUrl } : item,
                        ),
                      )
                    }
                    onClose={() => setVideoAssetsOpenId(null)}
                  />
                )}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
