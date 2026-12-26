import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { EQUIPMENT_OPTIONS, MUSCLE_GROUP_OPTIONS } from '../admin/format.ts';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { Badge } from '../components/ui/Badge.tsx';
import { Button } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { FormField, inputClasses } from '../components/ui/FormField.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import {
  createCustomExercise,
  deactivateCustomExercise,
  listExercises,
  reactivateCustomExercise,
} from '../professional/api.ts';
import type { ExerciseResponse } from '../professional/types.ts';
import { formatEquipment, formatMuscleGroup } from '../student/format.ts';
import type { Equipment, MuscleGroup } from '../student/types.ts';

/** Catálogo visível (padrão + personalizados) e CRUD de exercícios da academia (EXE-05..EXE-07). */
export function ProfessionalExercisesPage() {
  const { user, accessToken, selectedAcademyId, clearSession } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];
  const activeAcademyId =
    availableMemberships.find((m) => m.academyId === selectedAcademyId)
      ?.academyId ?? availableMemberships[0]?.academyId ?? null;

  const [exercises, setExercises] = useState<ExerciseResponse[]>([]);
  const [search, setSearch] = useState('');
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [name, setName] = useState('');
  const [muscleGroup, setMuscleGroup] = useState<MuscleGroup | ''>('');
  const [equipment, setEquipment] = useState<Equipment | ''>('');
  const [videoUrl, setVideoUrl] = useState('');
  const [description, setDescription] = useState('');
  const [isSaving, setIsSaving] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);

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
    listExercises(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      { q: search, page: 0, size: 50 },
    )
      .then((page) => {
        if (!controller.signal.aborted) {
          setExercises(page.items);
        }
      })
      .catch((err: unknown) => {
        const msg = handleError(err, 'Não foi possível carregar os exercícios.');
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
  }, [accessToken, activeAcademyId, search, handleError, reloadKey]);

  const matchingSuggestions = useMemo(() => {
    const query = name.trim().toLocaleLowerCase('pt-BR');
    const pool = query
      ? exercises.filter((ex) =>
          ex.name.toLocaleLowerCase('pt-BR').includes(query),
        )
      : exercises;
    return pool.slice(0, 8);
  }, [exercises, name]);

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || isSaving) {
      return;
    }
    if (!name.trim()) {
      setFeedback({ variant: 'error', message: 'Nome do exercício é obrigatório.' });
      return;
    }
    setIsSaving(true);
    setFeedback(null);
    try {
      await createCustomExercise(
        { accessToken, academyId: activeAcademyId },
        {
          name: name.trim(),
          muscleGroup: muscleGroup || null,
          equipment: equipment || null,
          videoUrl: videoUrl.trim() || null,
          description: description.trim() || null,
        },
      );
      setName('');
      setMuscleGroup('');
      setEquipment('');
      setVideoUrl('');
      setDescription('');
      setIsFormOpen(false);
      setFeedback({ variant: 'success', message: 'Exercício personalizado criado.' });
      setReloadKey((k) => k + 1);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível criar o exercício.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleToggle(ex: ExerciseResponse) {
    if (!accessToken || !activeAcademyId || busyId) {
      return;
    }
    setBusyId(ex.id);
    setFeedback(null);
    try {
      const opts = { accessToken, academyId: activeAcademyId };
      if (ex.active) {
        await deactivateCustomExercise(opts, ex.id);
        setFeedback({ variant: 'success', message: `"${ex.name}" desativado.` });
      } else {
        await reactivateCustomExercise(opts, ex.id);
        setFeedback({ variant: 'success', message: `"${ex.name}" reativado.` });
      }
      setReloadKey((k) => k + 1);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível alterar o exercício.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setBusyId(null);
    }
  }

  return (
    <section className="mx-auto max-w-6xl space-y-6">
      <header className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Exercícios</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Biblioteca padrão da plataforma e exercícios personalizados da sua academia.
          </p>
        </div>
        <Button onClick={() => setIsFormOpen((v) => !v)}>
          {isFormOpen ? 'Fechar formulário' : 'Novo exercício personalizado'}
        </Button>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {isFormOpen && (
        <form
          onSubmit={handleCreate}
          className="space-y-4 rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
        >
          <h2 className="text-base font-semibold text-ink">
            Novo exercício personalizado
          </h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField
              id="pex-name"
              label="Nome"
              hint="Clique em uma sugestão abaixo para preencher automaticamente ou confira se o exercício já existe na lista."
              required
              className="sm:col-span-2"
            >
              <input
                id="pex-name"
                type="text"
                list="catalog-exercise-suggestions"
                maxLength={120}
                placeholder="Digite ou escolha uma sugestão abaixo..."
                value={name}
                onChange={(e) => setName(e.target.value)}
                className={inputClasses(false)}
              />
              <datalist id="catalog-exercise-suggestions">
                {exercises.map((ex) => (
                  <option key={ex.id} value={ex.name} />
                ))}
              </datalist>
              {matchingSuggestions.length > 0 && (
                <div className="mt-2 flex flex-wrap gap-1.5" aria-label="Sugestões do catálogo">
                  {matchingSuggestions.map((ex) => (
                    <button
                      key={ex.id}
                      type="button"
                      onClick={() => {
                        setName(ex.name);
                        setMuscleGroup(ex.muscleGroup ?? '');
                        setEquipment(ex.equipment ?? '');
                        setDescription(ex.description ?? '');
                        setVideoUrl(ex.videoUrl ?? '');
                      }}
                      className="rounded-full border border-border-strong bg-canvas px-2.5 py-1 text-xs font-medium text-ink transition hover:border-brand hover:bg-brand-soft hover:text-brand-hover"
                    >
                      {ex.name}
                      {ex.origin === 'GLOBAL' ? ' (Padrão)' : ' (Custom)'}
                    </button>
                  ))}
                </div>
              )}
            </FormField>
            <FormField id="pex-group" label="Grupo muscular">
              <select
                id="pex-group"
                value={muscleGroup}
                onChange={(e) => setMuscleGroup(e.target.value as MuscleGroup | '')}
                className={inputClasses(false)}
              >
                <option value="">Não especificado</option>
                {MUSCLE_GROUP_OPTIONS.map((o) => (
                  <option key={o.value} value={o.value}>
                    {o.label}
                  </option>
                ))}
              </select>
            </FormField>
            <FormField id="pex-eq" label="Equipamento">
              <select
                id="pex-eq"
                value={equipment}
                onChange={(e) => setEquipment(e.target.value as Equipment | '')}
                className={inputClasses(false)}
              >
                <option value="">Não especificado</option>
                {EQUIPMENT_OPTIONS.map((o) => (
                  <option key={o.value} value={o.value}>
                    {o.label}
                  </option>
                ))}
              </select>
            </FormField>
            <FormField
              id="pex-video"
              label="URL de vídeo (YouTube ou Vimeo HTTPS)"
              className="sm:col-span-2"
            >
              <input
                id="pex-video"
                type="url"
                maxLength={500}
                value={videoUrl}
                onChange={(e) => setVideoUrl(e.target.value)}
                className={inputClasses(false)}
              />
            </FormField>
            <FormField id="pex-desc" label="Descrição" className="sm:col-span-2">
              <textarea
                id="pex-desc"
                rows={2}
                maxLength={1000}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                className={inputClasses(false)}
              />
            </FormField>
          </div>
          <div className="flex justify-end">
            <Button type="submit" disabled={isSaving}>
              {isSaving ? 'Salvando...' : 'Cadastrar exercício'}
            </Button>
          </div>
        </form>
      )}

      <div className="max-w-sm">
        <label htmlFor="pex-search" className="sr-only">
          Buscar exercício
        </label>
        <input
          id="pex-search"
          type="search"
          placeholder="Buscar por nome..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className={inputClasses(false, 'mt-0')}
        />
      </div>

      {isLoading ? (
        <LoadingState message="Carregando exercícios..." />
      ) : error ? (
        <ErrorState
          message={error}
          onRetry={() => setReloadKey((k) => k + 1)}
          retryAriaLabel="Tentar carregar exercícios novamente"
        />
      ) : exercises.length === 0 ? (
        <EmptyState
          title="Nenhum exercício encontrado"
          description="Ajuste a busca ou cadastre um exercício personalizado."
        />
      ) : (
        <ul className="space-y-3">
          {exercises.map((ex) => {
            const groupLabel = formatMuscleGroup(ex.muscleGroup);
            const eqLabel = formatEquipment(ex.equipment);
            return (
              <li
                key={ex.id}
                className="flex flex-col gap-3 rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:flex-row sm:items-start sm:justify-between"
              >
                <div className="min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="break-words text-base font-semibold text-ink">
                      {ex.name}
                    </h2>
                    <Badge variant={ex.origin === 'GLOBAL' ? 'neutral' : 'brand'}>
                      {ex.origin === 'GLOBAL' ? 'Padrão' : 'Personalizado'}
                    </Badge>
                    <Badge variant={ex.active ? 'success' : 'danger'}>
                      {ex.active ? 'Ativo' : 'Inativo'}
                    </Badge>
                    {groupLabel && <Badge variant="neutral">{groupLabel}</Badge>}
                    {eqLabel && <Badge variant="neutral">{eqLabel}</Badge>}
                  </div>
                  {ex.description && (
                    <p className="break-words text-sm text-ink-muted">
                      {ex.description}
                    </p>
                  )}
                  {ex.videoUrl && ex.videoUrl.startsWith('https://') && (
                    <a
                      href={ex.videoUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-block break-all text-xs text-brand underline"
                    >
                      Ver vídeo demonstrativo
                    </a>
                  )}
                </div>

                {ex.origin === 'CUSTOM' && (
                  <Button
                    size="sm"
                    variant="ghost"
                    disabled={busyId === ex.id}
                    onClick={() => void handleToggle(ex)}
                  >
                    {ex.active ? 'Desativar' : 'Reativar'}
                  </Button>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
