import { useState, type FormEvent } from 'react';
import { formatSuggestedLoadKg } from '../student/format.ts';
import type {
  ExecutedSetResponse,
  SaveExecutedSetPayload,
} from '../student/types.ts';

const MAX_NOTES_LENGTH = 500;
const MAX_JAVA_INT = 2_147_483_647;
const INTEGER_REGEX = /^\d+$/;
const LOAD_KG_REGEX = /^\d{1,4}(\.\d{1,2})?$/;

interface SetFormValues {
  reps: string;
  loadKg: string;
  completed: boolean;
  notes: string;
}

const EMPTY_FORM: SetFormValues = {
  reps: '',
  loadKg: '',
  completed: true,
  notes: '',
};

function formFromSet(set: ExecutedSetResponse): SetFormValues {
  return {
    reps: set.performedReps === null ? '' : String(set.performedReps),
    loadKg:
      set.performedLoadKg === null
        ? ''
        : String(set.performedLoadKg).replace('.', ','),
    completed: set.completed,
    notes: set.notes ?? '',
  };
}

function parseSetForm(
  form: SetFormValues,
): { payload: SaveExecutedSetPayload } | { error: string } {
  const rawReps = form.reps.trim();
  let performedReps: number | null = null;
  if (rawReps) {
    if (!INTEGER_REGEX.test(rawReps)) {
      return {
        error: 'Repetições devem ser um número inteiro maior ou igual a 0.',
      };
    }
    performedReps = Number(rawReps);
    if (!Number.isSafeInteger(performedReps) || performedReps > MAX_JAVA_INT) {
      return { error: 'Valor de repetições inválido.' };
    }
  }

  const rawLoad = form.loadKg.trim().replace(',', '.');
  let performedLoadKg: number | null = null;
  if (rawLoad) {
    if (!LOAD_KG_REGEX.test(rawLoad)) {
      return {
        error:
          'Carga deve estar entre 0 e 9999,99 kg com até 2 casas decimais.',
      };
    }
    performedLoadKg = Number(rawLoad);
  }

  const trimmedNotes = form.notes.trim();
  if (trimmedNotes.length > MAX_NOTES_LENGTH) {
    return {
      error: `Observações da série devem ter no máximo ${MAX_NOTES_LENGTH} caracteres.`,
    };
  }

  return {
    payload: {
      performedReps,
      performedLoadKg,
      completed: form.completed,
      notes: trimmedNotes ? trimmedNotes : null,
    },
  };
}

interface ExerciseSetsEditorProps {
  exerciseId: string;
  sets: ExecutedSetResponse[];
  editable: boolean;
  isBusy: boolean;
  onAddSet: (payload: SaveExecutedSetPayload) => Promise<void>;
  onUpdateSet: (setId: string, payload: SaveExecutedSetPayload) => Promise<void>;
  onDeleteSet: (setId: string) => Promise<void>;
}

/**
 * Lista e gerencia as séries executadas (reps, carga kg, concluída e notas)
 * dentro de um exercício da sessão do aluno (ALP-06).
 */
export function ExerciseSetsEditor({
  exerciseId,
  sets,
  editable,
  isBusy,
  onAddSet,
  onUpdateSet,
  onDeleteSet,
}: ExerciseSetsEditorProps) {
  const [newForm, setNewForm] = useState<SetFormValues>(EMPTY_FORM);
  const [editingSetId, setEditingSetId] = useState<string | null>(null);
  const [editForm, setEditForm] = useState<SetFormValues>(EMPTY_FORM);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  async function handleAddSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setErrorMessage(null);
    const parsed = parseSetForm(newForm);
    if ('error' in parsed) {
      setErrorMessage(parsed.error);
      return;
    }
    try {
      await onAddSet(parsed.payload);
      setNewForm(EMPTY_FORM);
    } catch (error: unknown) {
      setErrorMessage(
        error instanceof Error
          ? error.message
          : 'Não foi possível registrar a série.',
      );
    }
  }

  async function handleEditSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editingSetId) {
      return;
    }
    setErrorMessage(null);
    const parsed = parseSetForm(editForm);
    if ('error' in parsed) {
      setErrorMessage(parsed.error);
      return;
    }
    try {
      await onUpdateSet(editingSetId, parsed.payload);
      setEditingSetId(null);
    } catch (error: unknown) {
      setErrorMessage(
        error instanceof Error
          ? error.message
          : 'Não foi possível atualizar a série.',
      );
    }
  }

  async function handleToggleCompleted(set: ExecutedSetResponse) {
    setErrorMessage(null);
    try {
      await onUpdateSet(set.id, {
        performedReps: set.performedReps,
        performedLoadKg: set.performedLoadKg,
        completed: !set.completed,
        notes: set.notes,
      });
    } catch (error: unknown) {
      setErrorMessage(
        error instanceof Error
          ? error.message
          : 'Não foi possível atualizar o status da série.',
      );
    }
  }

  async function handleDelete(setId: string) {
    setErrorMessage(null);
    try {
      await onDeleteSet(setId);
      if (editingSetId === setId) {
        setEditingSetId(null);
      }
    } catch (error: unknown) {
      setErrorMessage(
        error instanceof Error
          ? error.message
          : 'Não foi possível remover a série.',
      );
    }
  }

  return (
    <div className="mt-4 space-y-3 border-t border-slate-100 pt-4">
      <div className="flex items-center justify-between">
        <h4 className="text-xs font-semibold tracking-wide text-slate-600 uppercase">
          Séries registradas
        </h4>
        <span className="text-xs text-slate-500">
          {sets.length} {sets.length === 1 ? 'série' : 'séries'}
        </span>
      </div>

      {sets.length === 0 ? (
        <p className="text-xs text-slate-500">
          Nenhuma série registrada para este exercício ainda.
        </p>
      ) : (
        <ul className="space-y-2">
          {[...sets]
            .sort((a, b) => a.setNumber - b.setNumber)
            .map((set) => {
            const isEditing = editable && editingSetId === set.id;
            return (
              <li
                key={set.id}
                className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm"
              >
                {isEditing ? (
                  <form
                    onSubmit={handleEditSubmit}
                    noValidate
                    className="space-y-2.5"
                  >
                    <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
                      <label className="block text-xs font-medium text-slate-600">
                        Repetições
                        <input
                          type="text"
                          inputMode="numeric"
                          value={editForm.reps}
                          onChange={(e) =>
                            setEditForm((prev) => ({
                              ...prev,
                              reps: e.target.value,
                            }))
                          }
                          disabled={isBusy}
                          className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
                        />
                      </label>
                      <label className="block text-xs font-medium text-slate-600">
                        Carga (kg)
                        <input
                          type="text"
                          inputMode="decimal"
                          value={editForm.loadKg}
                          onChange={(e) =>
                            setEditForm((prev) => ({
                              ...prev,
                              loadKg: e.target.value,
                            }))
                          }
                          disabled={isBusy}
                          className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
                        />
                      </label>
                      <label className="col-span-2 block text-xs font-medium text-slate-600 sm:col-span-1">
                        Observações
                        <input
                          type="text"
                          value={editForm.notes}
                          onChange={(e) =>
                            setEditForm((prev) => ({
                              ...prev,
                              notes: e.target.value,
                            }))
                          }
                          disabled={isBusy}
                          className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
                        />
                      </label>
                    </div>
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <label className="inline-flex min-h-11 items-center gap-2 text-xs font-medium text-slate-700 sm:min-h-0">
                        <input
                          type="checkbox"
                          checked={editForm.completed}
                          onChange={(e) =>
                            setEditForm((prev) => ({
                              ...prev,
                              completed: e.target.checked,
                            }))
                          }
                          disabled={isBusy}
                          className="h-5 w-5 rounded border-slate-300 text-slate-900 sm:h-4 sm:w-4"
                        />
                        Concluída
                      </label>
                      <div className="flex w-full items-center gap-2 sm:w-auto">
                        <button
                          type="button"
                          onClick={() => {
                            setEditingSetId(null);
                            setErrorMessage(null);
                          }}
                          disabled={isBusy}
                          className="min-h-11 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:opacity-60 sm:min-h-0 sm:flex-none sm:px-2.5 sm:py-1"
                        >
                          Cancelar
                        </button>
                        <button
                          type="submit"
                          disabled={isBusy}
                          className="min-h-11 flex-1 rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-semibold text-white hover:bg-slate-800 disabled:opacity-60 sm:min-h-0 sm:flex-none sm:py-1"
                        >
                          Salvar
                        </button>
                      </div>
                    </div>
                  </form>
                ) : (
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                    <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">
                      <span className="font-semibold text-slate-900">
                        Série {set.setNumber}
                      </span>
                      <span className="text-slate-700">
                        {set.performedReps !== null
                          ? `${set.performedReps} reps`
                          : 'Reps —'}
                      </span>
                      <span className="text-slate-700">
                        {set.performedLoadKg !== null
                          ? formatSuggestedLoadKg(set.performedLoadKg)
                          : 'Carga —'}
                      </span>
                      {!editable && (
                        <span
                          className={`inline-flex rounded-full px-2 py-0.5 text-[11px] font-medium ring-1 ${
                            set.completed
                              ? 'bg-emerald-50 text-emerald-700 ring-emerald-200'
                              : 'bg-slate-100 text-slate-600 ring-slate-200'
                          }`}
                        >
                          {set.completed ? 'Concluída' : 'Pendente'}
                        </span>
                      )}
                      {set.notes && (
                        <span className="w-full break-words text-xs whitespace-pre-line text-slate-500">
                          {set.notes}
                        </span>
                      )}
                    </div>

                    {editable && (
                      <div className="flex flex-wrap items-center gap-2">
                        <label className="inline-flex min-h-11 items-center gap-2 text-xs font-medium text-slate-700 sm:min-h-0 sm:gap-1.5">
                          <input
                            type="checkbox"
                            aria-label={`Marcar série ${set.setNumber} como concluída`}
                            checked={set.completed}
                            disabled={isBusy}
                            onChange={() => void handleToggleCompleted(set)}
                            className="h-5 w-5 rounded border-slate-300 text-slate-900 sm:h-4 sm:w-4"
                          />
                          Concluída
                        </label>
                        <button
                          type="button"
                          disabled={isBusy}
                          onClick={() => {
                            setErrorMessage(null);
                            setEditForm(formFromSet(set));
                            setEditingSetId(set.id);
                          }}
                          className="min-h-11 rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-60 sm:min-h-0 sm:px-2 sm:py-1"
                        >
                          Editar
                        </button>
                        <button
                          type="button"
                          disabled={isBusy}
                          onClick={() => void handleDelete(set.id)}
                          className="min-h-11 rounded-md border border-red-200 bg-white px-3 py-1.5 text-xs font-medium text-red-700 hover:bg-red-50 disabled:opacity-60 sm:min-h-0 sm:px-2 sm:py-1"
                        >
                          Remover
                        </button>
                      </div>
                    )}
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}

      {errorMessage && (
        <p
          role="alert"
          className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700"
        >
          {errorMessage}
        </p>
      )}

      {editable && (
        <form
          onSubmit={handleAddSubmit}
          noValidate
          className="rounded-xl border border-dashed border-slate-300 bg-white p-3"
        >
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            <label
              htmlFor={`reps-${exerciseId}`}
              className="block text-xs font-medium text-slate-600"
            >
              Repetições
              <input
                id={`reps-${exerciseId}`}
                type="text"
                inputMode="numeric"
                placeholder="ex.: 10"
                value={newForm.reps}
                onChange={(e) =>
                  setNewForm((prev) => ({ ...prev, reps: e.target.value }))
                }
                disabled={isBusy}
                className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
              />
            </label>
            <label
              htmlFor={`load-${exerciseId}`}
              className="block text-xs font-medium text-slate-600"
            >
              Carga (kg)
              <input
                id={`load-${exerciseId}`}
                type="text"
                inputMode="decimal"
                placeholder="ex.: 60"
                value={newForm.loadKg}
                onChange={(e) =>
                  setNewForm((prev) => ({ ...prev, loadKg: e.target.value }))
                }
                disabled={isBusy}
                className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
              />
            </label>
            <label
              htmlFor={`notes-${exerciseId}`}
              className="col-span-2 block text-xs font-medium text-slate-600"
            >
              Observações (opcional)
              <input
                id={`notes-${exerciseId}`}
                type="text"
                placeholder="ex.: boa execução"
                value={newForm.notes}
                onChange={(e) =>
                  setNewForm((prev) => ({ ...prev, notes: e.target.value }))
                }
                disabled={isBusy}
                className="mt-1 block min-h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:py-1.5 sm:text-sm"
              />
            </label>
          </div>

          <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2">
            <label className="inline-flex min-h-11 items-center gap-2 text-xs font-medium text-slate-700 sm:min-h-0">
              <input
                type="checkbox"
                checked={newForm.completed}
                onChange={(e) =>
                  setNewForm((prev) => ({
                    ...prev,
                    completed: e.target.checked,
                  }))
                }
                disabled={isBusy}
                className="h-5 w-5 rounded border-slate-300 text-slate-900 sm:h-4 sm:w-4"
              />
              Marcar como concluída
            </label>
            <button
              type="submit"
              disabled={isBusy}
              className="min-h-11 w-full rounded-lg bg-slate-900 px-4 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60 sm:min-h-0 sm:w-auto sm:px-3.5 sm:py-1.5"
            >
              {isBusy ? 'Salvando...' : 'Adicionar série'}
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
