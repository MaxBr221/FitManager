import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import {
  createReminder,
  deleteReminder,
  fetchReminders,
  toggleReminder,
  updateReminder,
} from '../student/api.ts';
import { formatDateTime } from '../student/format.ts';
import type { DayOfWeek, ReminderResponse } from '../student/types.ts';

const DAY_OPTIONS: ReadonlyArray<{ value: DayOfWeek; short: string; label: string }> = [
  { value: 'MONDAY', short: 'Seg', label: 'Segunda-feira' },
  { value: 'TUESDAY', short: 'Ter', label: 'Terça-feira' },
  { value: 'WEDNESDAY', short: 'Qua', label: 'Quarta-feira' },
  { value: 'THURSDAY', short: 'Qui', label: 'Quinta-feira' },
  { value: 'FRIDAY', short: 'Sex', label: 'Sexta-feira' },
  { value: 'SATURDAY', short: 'Sáb', label: 'Sábado' },
  { value: 'SUNDAY', short: 'Dom', label: 'Domingo' },
];

const TIMEZONE_OPTIONS: ReadonlyArray<{ value: string; label: string }> = [
  { value: 'America/Sao_Paulo', label: 'Brasília (America/Sao_Paulo)' },
  { value: 'America/Manaus', label: 'Manaus (America/Manaus)' },
  { value: 'America/Recife', label: 'Recife (America/Recife)' },
  { value: 'America/Cuiaba', label: 'Cuiabá (America/Cuiaba)' },
  { value: 'UTC', label: 'UTC' },
];

const DEFAULT_TIMEZONE = 'America/Sao_Paulo';
const MAX_TITLE_LENGTH = 100;
const MAX_MESSAGE_LENGTH = 280;

interface RemindersViewState {
  academyId: string;
  items: ReminderResponse[] | null;
  error: string | null;
}

function formatDayShort(day: DayOfWeek): string {
  return DAY_OPTIONS.find((opt) => opt.value === day)?.short ?? day;
}

/** Gestão de lembretes semanais configuráveis da Área do Aluno (NOT-04, ALP-10). */
export function StudentRemindersPage() {
  const {
    user,
    accessToken,
    selectedAcademyId,
    selectAcademy,
    logout,
    clearSession,
  } = useAuth();
  const navigate = useNavigate();

  const availableMemberships = user
    ? getMembershipsForRole(user, 'STUDENT')
    : [];
  const activeMembership =
    availableMemberships.find(
      (membership) => membership.academyId === selectedAcademyId,
    ) ?? availableMemberships[0];
  const activeAcademyId = activeMembership?.academyId ?? null;

  const [reloadKey, setReloadKey] = useState(0);
  const [viewState, setViewState] = useState<RemindersViewState | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [title, setTitle] = useState('');
  const [message, setMessage] = useState('');
  const [daysOfWeek, setDaysOfWeek] = useState<DayOfWeek[]>([
    'MONDAY',
    'WEDNESDAY',
    'FRIDAY',
  ]);
  const [timeOfDay, setTimeOfDay] = useState('07:30');
  const [timezone, setTimezone] = useState(DEFAULT_TIMEZONE);
  const [sendEmail, setSendEmail] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);

  const mountedRef = useRef(true);
  const activeAcademyIdRef = useRef<string | null>(activeAcademyId);
  const titleInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    activeAcademyIdRef.current = activeAcademyId;
  }, [activeAcademyId]);

  useEffect(() => {
    if (activeAcademyId && activeAcademyId !== selectedAcademyId) {
      selectAcademy(activeAcademyId);
    }
  }, [activeAcademyId, selectedAcademyId, selectAcademy]);

  useEffect(() => {
    resetForm();
    setBusyKey(null);
    setConfirmDeleteId(null);
    setActionError(null);
    setStatusMessage(null);
  }, [activeAcademyId]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);

    fetchReminders({
      accessToken,
      academyId: activeAcademyId,
      signal: controller.signal,
    })
      .then((items) => {
        if (controller.signal.aborted) {
          return;
        }
        setViewState({ academyId: activeAcademyId, items, error: null });
        setIsLoading(false);
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted || isAbortError(error)) {
          return;
        }
        if (error instanceof ApiError && error.status === 401) {
          clearSession();
          navigate(ROUTES.login, { replace: true });
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          items: null,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar seus lembretes.',
        });
        setIsLoading(false);
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeAcademyId, reloadKey, clearSession, navigate]);

  function resetForm() {
    setEditingId(null);
    setTitle('');
    setMessage('');
    setDaysOfWeek(['MONDAY', 'WEDNESDAY', 'FRIDAY']);
    setTimeOfDay('07:30');
    setTimezone(DEFAULT_TIMEZONE);
    setSendEmail(false);
    setFormError(null);
  }

  function startEdit(reminder: ReminderResponse) {
    setEditingId(reminder.id);
    setTitle(reminder.title);
    setMessage(reminder.message);
    setDaysOfWeek([...reminder.daysOfWeek]);
    setTimeOfDay(reminder.timeOfDay.slice(0, 5));
    setTimezone(reminder.timezone);
    setSendEmail(reminder.sendEmail);
    setFormError(null);
    setActionError(null);
    setStatusMessage(null);
    setConfirmDeleteId(null);
    titleInputRef.current?.focus();
  }

  function toggleDay(day: DayOfWeek) {
    setDaysOfWeek((current) =>
      current.includes(day)
        ? current.filter((item) => item !== day)
        : [...current, day],
    );
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || !activeAcademyId || busyKey !== null) {
      return;
    }

    const trimmedTitle = title.trim();
    const trimmedMessage = message.trim();
    if (!trimmedTitle) {
      setFormError('Informe um título para o lembrete.');
      return;
    }
    if (!trimmedMessage) {
      setFormError('Informe uma mensagem para o lembrete.');
      return;
    }
    if (daysOfWeek.length === 0) {
      setFormError('Selecione ao menos um dia da semana.');
      return;
    }
    if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(timeOfDay)) {
      setFormError('Informe um horário válido (HH:mm).');
      return;
    }

    const requestAcademyId = activeAcademyId;
    const payload = {
      title: trimmedTitle,
      message: trimmedMessage,
      daysOfWeek,
      timeOfDay,
      timezone,
      sendEmail,
    };

    setBusyKey('form');
    setFormError(null);
    setActionError(null);
    setStatusMessage(null);

    try {
      if (editingId) {
        await updateReminder(
          { accessToken, academyId: requestAcademyId },
          editingId,
          payload,
        );
      } else {
        await createReminder(
          { accessToken, academyId: requestAcademyId },
          payload,
        );
      }
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      setStatusMessage(
        editingId
          ? 'Lembrete atualizado com sucesso.'
          : 'Lembrete criado com sucesso.',
      );
      resetForm();
      setReloadKey((current) => current + 1);
    } catch (error: unknown) {
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      setFormError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível salvar o lembrete.',
      );
    } finally {
      if (mountedRef.current && activeAcademyIdRef.current === requestAcademyId) {
        setBusyKey(null);
      }
    }
  }

  async function handleToggle(reminder: ReminderResponse) {
    if (!accessToken || !activeAcademyId || busyKey !== null) {
      return;
    }
    const requestAcademyId = activeAcademyId;
    setBusyKey(`toggle-${reminder.id}`);
    setActionError(null);
    setStatusMessage(null);
    try {
      await toggleReminder(
        { accessToken, academyId: requestAcademyId },
        reminder.id,
        !reminder.enabled,
      );
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      setStatusMessage(
        !reminder.enabled ? 'Lembrete ativado.' : 'Lembrete pausado.',
      );
      setReloadKey((current) => current + 1);
    } catch (error: unknown) {
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      setActionError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível atualizar o estado do lembrete.',
      );
    } finally {
      if (mountedRef.current && activeAcademyIdRef.current === requestAcademyId) {
        setBusyKey(null);
      }
    }
  }

  async function handleDelete(reminderId: string) {
    if (!accessToken || !activeAcademyId || busyKey !== null) {
      return;
    }
    const requestAcademyId = activeAcademyId;
    setBusyKey(`delete-${reminderId}`);
    setActionError(null);
    setStatusMessage(null);
    try {
      await deleteReminder(
        { accessToken, academyId: requestAcademyId },
        reminderId,
      );
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      if (editingId === reminderId) {
        resetForm();
      }
      setConfirmDeleteId(null);
      setStatusMessage('Lembrete excluído.');
      setReloadKey((current) => current + 1);
    } catch (error: unknown) {
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      setActionError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível excluir o lembrete.',
      );
    } finally {
      if (mountedRef.current && activeAcademyIdRef.current === requestAcademyId) {
        setBusyKey(null);
      }
    }
  }

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  const currentView =
    viewState && viewState.academyId === activeAcademyId ? viewState : null;
  const items = currentView?.items ?? null;

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-col gap-3 px-4 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-4 sm:px-6 sm:py-5">
          <div className="min-w-0">
            <Link
              to={ROUTES.studentNotifications}
              className="inline-flex min-h-11 items-center text-xs font-semibold tracking-wide text-slate-500 uppercase hover:text-slate-900 sm:min-h-0"
            >
              ← Voltar às notificações
            </Link>
            <h1 className="mt-0.5 break-words text-xl font-bold tracking-tight text-slate-900 sm:mt-1 sm:text-2xl">
              Lembretes
            </h1>
            {activeMembership && availableMemberships.length === 1 && (
              <p className="mt-0.5 break-words text-sm text-slate-600">
                {activeMembership.academyName}
              </p>
            )}
          </div>

          <div className="flex min-w-0 flex-col gap-2 sm:flex-row sm:items-center sm:gap-3">
            {availableMemberships.length > 1 && (
              <div className="flex min-w-0 flex-col gap-1 sm:flex-row sm:items-center sm:gap-2">
                <label
                  htmlFor="academy-select"
                  className="shrink-0 text-xs font-medium text-slate-600 sm:text-sm"
                >
                  Academia ativa
                </label>
                <select
                  id="academy-select"
                  value={activeAcademyId ?? ''}
                  onChange={(event) => selectAcademy(event.target.value)}
                  className="min-h-11 w-full min-w-0 rounded-lg border border-slate-300 bg-white px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:w-auto sm:py-1.5 sm:text-sm"
                >
                  {availableMemberships.map((membership) => (
                    <option
                      key={membership.academyId}
                      value={membership.academyId}
                    >
                      {membership.academyName}
                    </option>
                  ))}
                </select>
              </div>
            )}

            <button
              type="button"
              onClick={handleLogout}
              className="min-h-11 self-start rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/30 focus:outline-none sm:min-h-0 sm:self-auto sm:px-3.5 sm:py-1.5"
            >
              Sair
            </button>
          </div>
        </div>
      </header>

      <main
        id="main-content"
        tabIndex={-1}
        className="mx-auto max-w-5xl space-y-6 px-4 pt-5 pb-[calc(5.5rem+env(safe-area-inset-bottom))] sm:px-6 sm:py-8"
      >
        <div aria-live="polite" className="empty:hidden">
          {statusMessage && (
            <p
              role="status"
              className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-sm text-emerald-800"
            >
              {statusMessage}
            </p>
          )}
        </div>

        {actionError && (
          <div
            role="alert"
            className="rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
          >
            {actionError}
          </div>
        )}

        <section
          aria-labelledby="reminder-form-heading"
          className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
        >
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
            <h2
              id="reminder-form-heading"
              className="text-base font-semibold text-slate-900"
            >
              {editingId ? 'Editar lembrete' : 'Novo lembrete'}
            </h2>
            {editingId && (
              <button
                type="button"
                onClick={resetForm}
                className="min-h-11 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100 sm:min-h-0"
              >
                Cancelar edição
              </button>
            )}
          </div>

          <form onSubmit={(event) => void handleSubmit(event)} className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="min-w-0">
                <label
                  htmlFor="reminder-title"
                  className="block text-sm font-medium text-slate-700"
                >
                  Título
                </label>
                <input
                  ref={titleInputRef}
                  id="reminder-title"
                  type="text"
                  maxLength={MAX_TITLE_LENGTH}
                  aria-invalid={Boolean(formError)}
                  aria-describedby={formError ? 'reminder-form-error' : undefined}
                  value={title}
                  onChange={(event) => setTitle(event.target.value)}
                  placeholder="Ex.: Treino de força"
                  className="mt-1 block min-h-11 w-full min-w-0 rounded-lg border border-slate-300 px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:text-sm"
                />
              </div>

              <div className="min-w-0">
                <label
                  htmlFor="reminder-time"
                  className="block text-sm font-medium text-slate-700"
                >
                  Horário
                </label>
                <input
                  id="reminder-time"
                  type="time"
                  value={timeOfDay}
                  onChange={(event) => setTimeOfDay(event.target.value)}
                  className="mt-1 block min-h-11 w-full max-w-full min-w-0 rounded-lg border border-slate-300 px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:text-sm"
                />
              </div>
            </div>

            <div className="min-w-0">
              <label
                htmlFor="reminder-message"
                className="block text-sm font-medium text-slate-700"
              >
                Mensagem
              </label>
              <input
                id="reminder-message"
                type="text"
                maxLength={MAX_MESSAGE_LENGTH}
                value={message}
                onChange={(event) => setMessage(event.target.value)}
                placeholder="Ex.: Prepare sua garrafa de água e revise a ficha do dia."
                className="mt-1 block min-h-11 w-full min-w-0 rounded-lg border border-slate-300 px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:text-sm"
              />
            </div>

            <fieldset className="min-w-0">
              <legend className="text-sm font-medium text-slate-700">
                Dias da semana
              </legend>
              <div className="mt-2 flex flex-wrap gap-2">
                {DAY_OPTIONS.map((opt) => {
                  const selected = daysOfWeek.includes(opt.value);
                  return (
                    <button
                      key={opt.value}
                      type="button"
                      aria-label={opt.label}
                      aria-pressed={selected}
                      onClick={() => toggleDay(opt.value)}
                      className={`min-h-11 min-w-11 rounded-lg px-3 py-2 text-xs font-semibold transition sm:min-h-0 sm:min-w-0 sm:py-1.5 ${
                        selected
                          ? 'bg-slate-900 text-white'
                          : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-100'
                      }`}
                    >
                      {opt.short}
                    </button>
                  );
                })}
              </div>
            </fieldset>

            <div className="grid gap-4 sm:grid-cols-2 sm:items-end">
              <div className="min-w-0">
                <label
                  htmlFor="reminder-timezone"
                  className="block text-sm font-medium text-slate-700"
                >
                  Fuso horário
                </label>
                <select
                  id="reminder-timezone"
                  value={timezone}
                  onChange={(event) => setTimezone(event.target.value)}
                  className="mt-1 block min-h-11 w-full min-w-0 rounded-lg border border-slate-300 bg-white px-3 py-2 text-base text-slate-900 focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:text-sm"
                >
                  {TIMEZONE_OPTIONS.map((tz) => (
                    <option key={tz.value} value={tz.value}>
                      {tz.label}
                    </option>
                  ))}
                  {!TIMEZONE_OPTIONS.some((tz) => tz.value === timezone) && (
                    <option value={timezone}>{timezone}</option>
                  )}
                </select>
              </div>

              <label className="inline-flex min-h-11 cursor-pointer items-center gap-2 text-sm text-slate-700 sm:min-h-0 sm:pb-2">
                <input
                  type="checkbox"
                  checked={sendEmail}
                  onChange={(event) => setSendEmail(event.target.checked)}
                  className="h-4 w-4 rounded border-slate-300 text-slate-900 focus:ring-slate-900/30"
                />
                <span>Enviar também por e-mail</span>
              </label>
            </div>

            {formError && (
              <p
                id="reminder-form-error"
                role="alert"
                className="text-sm font-medium text-red-700"
              >
                {formError}
              </p>
            )}

            <div className="flex justify-end">
              <button
                type="submit"
                disabled={busyKey !== null}
                className="min-h-11 rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-0 sm:py-2"
              >
                {busyKey === 'form'
                  ? 'Salvando...'
                  : editingId
                    ? 'Salvar alterações'
                    : 'Criar lembrete'}
              </button>
            </div>
          </form>
        </section>

        {isLoading && !currentView && (
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando lembretes...
          </div>
        )}

        {currentView?.error && (
          <div
            role="alert"
            className="flex flex-col items-start gap-2 rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-700 sm:flex-row sm:items-center sm:justify-between"
          >
            <span>{currentView.error}</span>
            <button
              type="button"
              onClick={() => {
                setViewState(null);
                setReloadKey((current) => current + 1);
              }}
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-100 sm:min-h-0 sm:px-3 sm:py-1.5"
            >
              Tentar novamente
            </button>
          </div>
        )}

        {items && !currentView?.error && (
          <section
            aria-label="Seus lembretes"
            aria-busy={isLoading}
            className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
          >
            {items.length === 0 ? (
              <div className="rounded-xl border border-dashed border-slate-300 bg-slate-50 p-6 text-center text-sm text-slate-600">
                Você ainda não configurou nenhum lembrete.
              </div>
            ) : (
              <ul className="divide-y divide-slate-100">
                {items.map((item) => (
                  <li
                    key={item.id}
                    className={`-mx-2 flex flex-col gap-3 rounded-xl px-2 py-4 sm:flex-row sm:items-start sm:justify-between ${
                      item.enabled ? 'bg-white' : 'bg-slate-50/70'
                    }`}
                  >
                    <div className="min-w-0 space-y-1.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="break-words text-sm font-semibold text-slate-900">
                          {item.title}
                        </h3>
                        <span
                          className={`inline-flex rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                            item.enabled
                              ? 'bg-emerald-100 text-emerald-800'
                              : 'bg-slate-200 text-slate-700'
                          }`}
                        >
                          {item.enabled ? 'Ativo' : 'Pausado'}
                        </span>
                        {item.sendEmail && (
                          <span className="inline-flex rounded-full bg-sky-100 px-2 py-0.5 text-[10px] font-semibold text-sky-800">
                            E-mail
                          </span>
                        )}
                      </div>
                      <p className="break-words text-sm text-slate-700">
                        {item.message}
                      </p>
                      <p className="break-words text-xs text-slate-600">
                        {item.daysOfWeek.map(formatDayShort).join(', ')} às{' '}
                        {item.timeOfDay.slice(0, 5)} ({item.timezone})
                      </p>
                      {item.nextTriggerAt && (
                        <p className="text-xs text-slate-600">
                          Próximo disparo: {formatDateTime(item.nextTriggerAt)}
                        </p>
                      )}
                    </div>

                    <div className="flex shrink-0 flex-wrap items-center gap-2">
                      <button
                        type="button"
                        disabled={busyKey !== null}
                        onClick={() => void handleToggle(item)}
                        className="min-h-11 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:opacity-50 sm:min-h-0"
                      >
                        {item.enabled ? 'Pausar' : 'Ativar'}
                      </button>
                      <button
                        type="button"
                        disabled={busyKey !== null}
                        onClick={() => startEdit(item)}
                        className="min-h-11 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:opacity-50 sm:min-h-0"
                      >
                        Editar
                      </button>
                      {confirmDeleteId === item.id ? (
                        <>
                          <button
                            type="button"
                            disabled={busyKey !== null}
                            onClick={() => void handleDelete(item.id)}
                            className="min-h-11 rounded-lg bg-red-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-700 disabled:opacity-50 sm:min-h-0"
                          >
                            Confirmar exclusão
                          </button>
                          <button
                            type="button"
                            onClick={() => setConfirmDeleteId(null)}
                            className="min-h-11 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100 sm:min-h-0"
                          >
                            Cancelar
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          disabled={busyKey !== null}
                          onClick={() => setConfirmDeleteId(item.id)}
                          className="min-h-11 rounded-lg border border-red-200 bg-white px-3 py-1.5 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50 sm:min-h-0"
                        >
                          Excluir
                        </button>
                      )}
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>
        )}
      </main>
    </div>
  );
}
