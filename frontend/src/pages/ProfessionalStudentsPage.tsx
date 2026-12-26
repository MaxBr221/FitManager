import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import { LoadTrendChart } from '../components/professional/LoadTrendChart.tsx';
import { ActivationInviteShare } from '../components/ui/ActivationInviteShare.tsx';
import { Badge } from '../components/ui/Badge.tsx';
import { Button } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { FormField, inputClasses } from '../components/ui/FormField.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';
import {
  deactivateStudent,
  decideAssistantSuggestion,
  generateStudentAssistantSuggestions,
  getStudentAssistantSummary,
  getStudentAssistantTrends,
  listStudents,
  listStudentSuggestionHistory,
  reactivateStudent,
  registerStudent,
} from '../professional/api.ts';
import type {
  AssistantSuggestionRecordResponse,
  StudentHistorySummaryResponse,
  StudentResponse,
  StudentTrendsResponse,
} from '../professional/types.ts';

const TREND_LABEL: Record<string, string> = {
  IMPROVING: 'Em alta',
  STABLE: 'Estável',
  DECLINING: 'Em queda',
  INSUFFICIENT_DATA: 'Dados insuficientes',
};

/** Gestão de alunos + painel integrado do Assistente Analítico (IA-02..IA-06). */
export function ProfessionalStudentsPage() {
  const { user, accessToken, selectedAcademyId, clearSession } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'PROFESSIONAL')
    : [];
  const activeAcademyId =
    availableMemberships.find((m) => m.academyId === selectedAcademyId)
      ?.academyId ?? availableMemberships[0]?.academyId ?? null;

  const [students, setStudents] = useState<StudentResponse[]>([]);
  const [search, setSearch] = useState('');
  const [isLoading, setIsLoading] = useState(true);
  const [listError, setListError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [issuedInvite, setIssuedInvite] = useState<{
    name: string;
    token: string;
    expiresAt: string | null;
  } | null>(null);
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);
  const [isSaving, setIsSaving] = useState(false);
  const [busyStudentId, setBusyStudentId] = useState<string | null>(null);
  const [confirmToggleId, setConfirmToggleId] = useState<string | null>(null);

  const [assistantStudentId, setAssistantStudentId] = useState<string | null>(null);
  const [aiSummary, setAiSummary] = useState<StudentHistorySummaryResponse | null>(null);
  const [aiTrends, setAiTrends] = useState<StudentTrendsResponse | null>(null);
  const [aiHistory, setAiHistory] = useState<AssistantSuggestionRecordResponse[]>([]);
  const [aiLoading, setAiLoading] = useState(false);
  const [aiError, setAiError] = useState<string | null>(null);
  const [explicitChecks, setExplicitChecks] = useState<Record<string, boolean>>({});
  const [decisionNotes, setDecisionNotes] = useState<Record<string, string>>({});
  const [busySuggestionId, setBusySuggestionId] = useState<string | null>(null);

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
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);
    setListError(null);

    listStudents(
      { accessToken, academyId: activeAcademyId, signal: controller.signal },
      { q: search, page: 0, size: 50 },
    )
      .then((page) => {
        if (!controller.signal.aborted) {
          setStudents(page.items);
        }
      })
      .catch((error: unknown) => {
        const message = handleError(error, 'Não foi possível carregar os alunos.');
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
  }, [accessToken, activeAcademyId, search, handleError, reloadKey]);

  const loadAssistantData = useCallback(
    async (studentId: string) => {
      if (!accessToken || !activeAcademyId) {
        return;
      }
      setAiLoading(true);
      setAiError(null);
      try {
        const opts = { accessToken, academyId: activeAcademyId };
        const [summary, trends, history] = await Promise.all([
          getStudentAssistantSummary(opts, studentId, 30),
          getStudentAssistantTrends(opts, studentId, 30),
          listStudentSuggestionHistory(opts, studentId),
        ]);
        setAiSummary(summary);
        setAiTrends(trends);
        setAiHistory(history);
      } catch (error) {
        const message = handleError(
          error,
          'Não foi possível carregar a análise assistida.',
        );
        if (message) {
          setAiError(message);
        }
      } finally {
        setAiLoading(false);
      }
    },
    [accessToken, activeAcademyId, handleError],
  );

  async function handleRegister(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || isSaving) {
      return;
    }
    if (!name.trim() || !email.trim()) {
      setFormError('Nome e e-mail do aluno são obrigatórios.');
      return;
    }
    setIsSaving(true);
    setFormError(null);
    setIssuedInvite(null);
    setFeedback(null);
    try {
      const created = await registerStudent(
        { accessToken, academyId: activeAcademyId },
        {
          name: name.trim(),
          email: email.trim(),
          phone: phone.trim() || null,
        },
      );
      setName('');
      setEmail('');
      setPhone('');
      setIsFormOpen(false);
      if (created.activationToken) {
        setIssuedInvite({
          name: created.name,
          token: created.activationToken,
          expiresAt: created.expiresAt,
        });
      }
      setFeedback({
        variant: 'success',
        message: `Aluno "${created.name}" cadastrado com sucesso.`,
      });
      setReloadKey((k) => k + 1);
    } catch (error) {
      const message = handleError(error, 'Não foi possível cadastrar o aluno.');
      if (message) {
        setFormError(message);
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleToggleActive(student: StudentResponse) {
    if (!accessToken || !activeAcademyId || busyStudentId) {
      return;
    }
    setBusyStudentId(student.studentId);
    setConfirmToggleId(null);
    setFeedback(null);
    try {
      const opts = { accessToken, academyId: activeAcademyId };
      const updated = student.active
        ? await deactivateStudent(opts, student.studentId)
        : await reactivateStudent(opts, student.studentId);
      setFeedback({
        variant: 'success',
        message: updated.active
          ? `Aluno "${updated.name}" reativado.`
          : `Aluno "${updated.name}" desativado preservando histórico.`,
      });
      setReloadKey((k) => k + 1);
    } catch (error) {
      const message = handleError(error, 'Não foi possível alterar o status do aluno.');
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyStudentId(null);
    }
  }

  async function handleGenerateSuggestions(studentId: string) {
    if (!accessToken || !activeAcademyId) {
      return;
    }
    setAiLoading(true);
    setAiError(null);
    try {
      await generateStudentAssistantSuggestions(
        { accessToken, academyId: activeAcademyId },
        studentId,
        30,
      );
      await loadAssistantData(studentId);
    } catch (error) {
      const message = handleError(error, 'Não foi possível gerar sugestões.');
      if (message) {
        setAiError(message);
      }
      setAiLoading(false);
    }
  }

  async function handleDecide(
    studentId: string,
    suggestionId: string,
    decision: 'APPROVED' | 'REJECTED',
  ) {
    if (!accessToken || !activeAcademyId || busySuggestionId) {
      return;
    }
    if (!explicitChecks[suggestionId]) {
      setAiError('Marque a confirmação explícita antes de registrar a decisão.');
      return;
    }
    setBusySuggestionId(suggestionId);
    setAiError(null);
    try {
      await decideAssistantSuggestion(
        { accessToken, academyId: activeAcademyId },
        suggestionId,
        decision,
        true,
        decisionNotes[suggestionId],
      );
      await loadAssistantData(studentId);
    } catch (error) {
      const message = handleError(error, 'Não foi possível registrar a decisão.');
      if (message) {
        setAiError(message);
      }
    } finally {
      setBusySuggestionId(null);
    }
  }

  return (
    <section className="mx-auto max-w-6xl space-y-6">
      <header className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Alunos</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Gerencie cadastros e consulte análises determinísticas (IA custo \$0).
          </p>
        </div>
        <Button onClick={() => setIsFormOpen((v) => !v)}>
          {isFormOpen ? 'Fechar cadastro' : 'Novo aluno'}
        </Button>
      </header>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}
      {issuedInvite && (
        <ActivationInviteShare
          recipientName={issuedInvite.name}
          token={issuedInvite.token}
          roleLabel="aluno"
          expiresAt={issuedInvite.expiresAt}
          onDismiss={() => setIssuedInvite(null)}
        />
      )}

      {isFormOpen && (
        <form
          onSubmit={handleRegister}
          noValidate
          className="space-y-4 rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
        >
          <h2 className="text-lg font-semibold text-ink">Cadastrar aluno</h2>
          {formError && <FormAlert variant="error">{formError}</FormAlert>}
          <div className="grid gap-4 sm:grid-cols-3">
            <FormField id="stu-name" label="Nome completo" required>
              <input
                id="stu-name"
                type="text"
                maxLength={120}
                value={name}
                onChange={(e) => setName(e.target.value)}
                className={inputClasses(false)}
              />
            </FormField>
            <FormField id="stu-email" label="E-mail" required>
              <input
                id="stu-email"
                type="email"
                maxLength={254}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className={inputClasses(false)}
              />
            </FormField>
            <FormField id="stu-phone" label="Telefone (opcional)">
              <input
                id="stu-phone"
                type="text"
                maxLength={30}
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                className={inputClasses(false)}
              />
            </FormField>
          </div>
          <div className="flex justify-end">
            <Button type="submit" disabled={isSaving}>
              {isSaving ? 'Cadastrando...' : 'Cadastrar aluno'}
            </Button>
          </div>
        </form>
      )}

      <div className="max-w-sm">
        <label htmlFor="stu-search" className="sr-only">
          Buscar aluno por nome ou e-mail
        </label>
        <input
          id="stu-search"
          type="search"
          placeholder="Buscar por nome ou e-mail"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className={inputClasses(false, 'mt-0')}
        />
      </div>

      {isLoading ? (
        <LoadingState message="Carregando alunos..." />
      ) : listError ? (
        <ErrorState
          message={listError}
          onRetry={() => setReloadKey((k) => k + 1)}
          retryAriaLabel="Tentar carregar alunos novamente"
        />
      ) : students.length === 0 ? (
        <EmptyState
          title="Nenhum aluno encontrado"
          description="Cadastre um aluno ou ajuste o filtro de busca."
        />
      ) : (
        <ul className="space-y-3">
          {students.map((student) => {
            const isAiOpen = assistantStudentId === student.studentId;
            return (
              <li
                key={student.studentId}
                className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm"
              >
                <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="break-words text-base font-semibold text-ink">
                        {student.name}
                      </h2>
                      <Badge variant={student.active ? 'success' : 'danger'}>
                        {student.active ? 'Ativo' : 'Inativo'}
                      </Badge>
                    </div>
                    <p className="mt-0.5 break-all text-sm text-ink-muted">
                      {student.email}
                      {student.phone ? ` · ${student.phone}` : ''}
                    </p>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <Button
                      size="sm"
                      variant={isAiOpen ? 'primary' : 'secondary'}
                      aria-expanded={isAiOpen}
                      onClick={() => {
                        if (isAiOpen) {
                          setAssistantStudentId(null);
                        } else {
                          setAssistantStudentId(student.studentId);
                          void loadAssistantData(student.studentId);
                        }
                      }}
                    >
                      Assistente IA
                    </Button>
                    {confirmToggleId === student.studentId ? (
                      <>
                        <Button
                          size="sm"
                          variant={student.active ? 'danger' : 'primary'}
                          disabled={busyStudentId === student.studentId}
                          onClick={() => handleToggleActive(student)}
                        >
                          Confirmar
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
                        variant="ghost"
                        onClick={() => setConfirmToggleId(student.studentId)}
                      >
                        {student.active ? 'Desativar' : 'Reativar'}
                      </Button>
                    )}
                  </div>
                </div>

                {isAiOpen && (
                  <div className="mt-4 space-y-4 rounded-xl border border-border-default bg-canvas p-4">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <h3 className="text-sm font-semibold text-ink">
                        Assistente Analítico (30 dias · local / \$0)
                      </h3>
                      <Button
                        size="sm"
                        variant="secondary"
                        disabled={aiLoading}
                        onClick={() => void handleGenerateSuggestions(student.studentId)}
                      >
                        Gerar sugestões pendentes
                      </Button>
                    </div>

                    {aiError && <FormAlert variant="error">{aiError}</FormAlert>}
                    {aiLoading ? (
                      <LoadingState message="Analisando registros..." />
                    ) : (
                      <>
                        {aiSummary && (
                          <div className="space-y-1 text-sm text-ink">
                            <p>{aiSummary.summaryText}</p>
                            {aiSummary.latestPrivateAssessmentNote && (
                              <p className="rounded-lg border border-border-default bg-surface p-2 text-xs text-ink-muted">
                                <span className="font-semibold">Observação privada:</span>{' '}
                                {aiSummary.latestPrivateAssessmentNote}
                              </p>
                            )}
                          </div>
                        )}
                        {aiTrends && (
                          <div className="space-y-2">
                            <p className="text-xs text-ink-muted">
                              Aderência:{' '}
                              <strong>{TREND_LABEL[aiTrends.adherenceTrend.direction]}</strong> ·
                              Volume:{' '}
                              <strong>{TREND_LABEL[aiTrends.volumeTrend.direction]}</strong> —{' '}
                              {aiTrends.summaryText}
                            </p>
                            <LoadTrendChart trends={aiTrends.exerciseTrends} />
                          </div>
                        )}
                        {aiHistory.length > 0 && (
                          <ul className="space-y-2">
                            {aiHistory.map((item) => (
                              <li
                                key={item.id}
                                className="space-y-2 rounded-lg border border-border-default bg-surface p-3"
                              >
                                <div className="flex flex-wrap items-center justify-between gap-2">
                                  <span className="text-sm font-semibold text-ink">
                                    {item.title}
                                  </span>
                                  <Badge
                                    variant={
                                      item.status === 'APPROVED'
                                        ? 'success'
                                        : item.status === 'REJECTED'
                                          ? 'danger'
                                          : 'warning'
                                    }
                                  >
                                    {item.status}
                                  </Badge>
                                </div>
                                <p className="text-xs text-ink-muted">{item.rationale}</p>
                                {item.status === 'PENDING_REVIEW' ? (
                                  <div className="space-y-2 pt-1">
                                    <label className="inline-flex items-center gap-2 text-xs font-medium text-ink">
                                      <input
                                        type="checkbox"
                                        checked={Boolean(explicitChecks[item.id])}
                                        onChange={(e) =>
                                          setExplicitChecks((prev) => ({
                                            ...prev,
                                            [item.id]: e.target.checked,
                                          }))
                                        }
                                      />
                                      Confirmo explicitamente minha decisão humana
                                    </label>
                                    <input
                                      type="text"
                                      maxLength={500}
                                      placeholder="Observação opcional da decisão"
                                      value={decisionNotes[item.id] ?? ''}
                                      onChange={(e) =>
                                        setDecisionNotes((prev) => ({
                                          ...prev,
                                          [item.id]: e.target.value,
                                        }))
                                      }
                                      className={inputClasses(false, 'mt-0')}
                                    />
                                    <div className="flex gap-2">
                                      <Button
                                        size="sm"
                                        disabled={busySuggestionId === item.id}
                                        onClick={() =>
                                          void handleDecide(
                                            student.studentId,
                                            item.id,
                                            'APPROVED',
                                          )
                                        }
                                      >
                                        Aprovar
                                      </Button>
                                      <Button
                                        size="sm"
                                        variant="danger"
                                        disabled={busySuggestionId === item.id}
                                        onClick={() =>
                                          void handleDecide(
                                            student.studentId,
                                            item.id,
                                            'REJECTED',
                                          )
                                        }
                                      >
                                        Recusar
                                      </Button>
                                    </div>
                                  </div>
                                ) : item.decisionNote ? (
                                  <p className="text-xs text-ink-subtle">
                                    Decisão: {item.decisionNote}
                                  </p>
                                ) : null}
                              </li>
                            ))}
                          </ul>
                        )}
                      </>
                    )}
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
