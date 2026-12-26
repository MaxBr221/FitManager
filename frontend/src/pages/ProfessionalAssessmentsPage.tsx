import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { Button } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { FormField, inputClasses } from '../components/ui/FormField.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import {
  createStudentAssessment,
  listStudentAssessments,
  listStudents,
} from '../professional/api.ts';
import type {
  ProfessionalAssessmentResponse,
  StudentResponse,
} from '../professional/types.ts';

function parseOptionalNumber(raw: string): number | null {
  const trimmed = raw.trim().replace(',', '.');
  if (!trimmed) {
    return null;
  }
  const n = Number(trimmed);
  return Number.isFinite(n) ? n : null;
}

/** Lançamento e consulta de Avaliações Físicas na Área do Profissional (AVA-01..AVA-05). */
export function ProfessionalAssessmentsPage() {
  const { user, accessToken, selectedAcademyId, clearSession } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];
  const activeAcademyId =
    availableMemberships.find((m) => m.academyId === selectedAcademyId)
      ?.academyId ?? availableMemberships[0]?.academyId ?? null;

  const [students, setStudents] = useState<StudentResponse[]>([]);
  const [selectedStudentId, setSelectedStudentId] = useState('');
  const [assessments, setAssessments] = useState<ProfessionalAssessmentResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [assessedOn, setAssessedOn] = useState(() =>
    new Date().toISOString().slice(0, 10),
  );
  const [weightKg, setWeightKg] = useState('');
  const [heightCm, setHeightCm] = useState('');
  const [bodyFatPercent, setBodyFatPercent] = useState('');
  const [observations, setObservations] = useState('');
  const [isSaving, setIsSaving] = useState(false);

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
      setAssessments([]);
      return;
    }
    const controller = new AbortController();
    listStudentAssessments(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      selectedStudentId,
    )
      .then((page) => {
        if (!controller.signal.aborted) {
          setAssessments(page.items);
        }
      })
      .catch((err: unknown) => {
        const msg = handleError(err, 'Não foi possível carregar as avaliações.');
        if (msg && !controller.signal.aborted) {
          setError(msg);
        }
      });
    return () => controller.abort();
  }, [accessToken, activeAcademyId, selectedStudentId, handleError, reloadKey]);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || !selectedStudentId || isSaving) {
      return;
    }
    const parsedWeight = parseOptionalNumber(weightKg);
    const parsedHeight = parseOptionalNumber(heightCm);
    const parsedFat = parseOptionalNumber(bodyFatPercent);
    if (
      parsedWeight === null &&
      parsedHeight === null &&
      parsedFat === null &&
      !observations.trim()
    ) {
      setFeedback({
        variant: 'error',
        message: 'Preencha ao menos peso, altura, % de gordura ou observação.',
      });
      return;
    }
    setIsSaving(true);
    setFeedback(null);
    try {
      await createStudentAssessment(
        { accessToken, academyId: activeAcademyId },
        selectedStudentId,
        {
          assessedOn: assessedOn || null,
          weightKg: parsedWeight,
          heightCm: parsedHeight,
          bodyFatPercent: parsedFat,
          observations: observations.trim() || null,
        },
      );
      setWeightKg('');
      setHeightCm('');
      setBodyFatPercent('');
      setObservations('');
      setFeedback({
        variant: 'success',
        message: 'Avaliação física registrada com sucesso!',
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      const msg = handleError(err, 'Não foi possível salvar a avaliação.');
      if (msg) {
        setFeedback({ variant: 'error', message: msg });
      }
    } finally {
      setIsSaving(false);
    }
  }

  return (
    <section className="mx-auto max-w-5xl space-y-6">
      <header>
        <h1 className="text-2xl font-bold tracking-tight text-ink">
          Avaliações físicas
        </h1>
        <p className="mt-1 text-sm text-ink-muted">
          Registre peso, altura, percentual de gordura e observações privadas do profissional.
        </p>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {isLoading ? (
        <LoadingState message="Carregando alunos..." />
      ) : error ? (
        <ErrorState
          message={error}
          onRetry={() => setReloadKey((k) => k + 1)}
          retryAriaLabel="Tentar carregar avaliações novamente"
        />
      ) : students.length === 0 ? (
        <EmptyState
          title="Nenhum aluno cadastrado"
          description="Cadastre um aluno primeiro na seção Alunos."
        />
      ) : (
        <>
          <div className="max-w-md">
            <FormField id="ava-student" label="Selecionar aluno">
              <select
                id="ava-student"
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
            onSubmit={handleSubmit}
            className="space-y-4 rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
          >
            <h2 className="text-base font-semibold text-ink">Nova avaliação</h2>
            <div className="grid gap-4 sm:grid-cols-4">
              <FormField id="ava-date" label="Data">
                <input
                  id="ava-date"
                  type="date"
                  value={assessedOn}
                  onChange={(e) => setAssessedOn(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
              <FormField id="ava-weight" label="Peso (kg)">
                <input
                  id="ava-weight"
                  type="number"
                  step="0.01"
                  min="0.1"
                  max="500"
                  placeholder="Ex.: 78.5"
                  value={weightKg}
                  onChange={(e) => setWeightKg(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
              <FormField id="ava-height" label="Altura (cm)">
                <input
                  id="ava-height"
                  type="number"
                  step="0.1"
                  min="1"
                  max="300"
                  placeholder="Ex.: 175"
                  value={heightCm}
                  onChange={(e) => setHeightCm(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
              <FormField id="ava-fat" label="% Gordura">
                <input
                  id="ava-fat"
                  type="number"
                  step="0.01"
                  min="0"
                  max="75"
                  placeholder="Ex.: 16.5"
                  value={bodyFatPercent}
                  onChange={(e) => setBodyFatPercent(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
              <FormField
                id="ava-obs"
                label="Observações privadas (ocultas ao aluno)"
                className="sm:col-span-4"
              >
                <textarea
                  id="ava-obs"
                  rows={2}
                  maxLength={2000}
                  value={observations}
                  onChange={(e) => setObservations(e.target.value)}
                  className={inputClasses(false)}
                />
              </FormField>
            </div>
            <div className="flex justify-end">
              <Button type="submit" disabled={isSaving}>
                {isSaving ? 'Salvando...' : 'Registrar avaliação'}
              </Button>
            </div>
          </form>

          {assessments.length === 0 ? (
            <EmptyState
              variant="compact"
              title="Nenhuma avaliação registrada"
              description="Use o formulário acima para lançar a primeira avaliação deste aluno."
            />
          ) : (
            <ul className="space-y-3">
              {assessments.map((item) => (
                <li
                  key={item.id}
                  className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-sm font-semibold text-ink">
                      Data: {item.assessedOn}
                    </h3>
                    <div className="flex flex-wrap gap-3 text-xs text-ink-muted">
                      {item.weightKg !== null && (
                        <span>
                          Peso: <strong>{item.weightKg} kg</strong>
                        </span>
                      )}
                      {item.heightCm !== null && (
                        <span>
                          Altura: <strong>{item.heightCm} cm</strong>
                        </span>
                      )}
                      {item.bodyFatPercent !== null && (
                        <span>
                          Gordura: <strong>{item.bodyFatPercent}%</strong>
                        </span>
                      )}
                    </div>
                  </div>
                  {item.observations && (
                    <p className="mt-2 rounded-lg bg-canvas p-2.5 text-xs text-ink-muted">
                      <span className="font-semibold">Privado:</span> {item.observations}
                    </p>
                  )}
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  );
}
