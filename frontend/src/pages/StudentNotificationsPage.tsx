import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { getMembershipsForRole, ROUTES } from '../auth/authorization.ts';
import {
  fetchNotifications,
  fetchUnreadNotificationsCount,
  markAllNotificationsAsRead,
  markNotificationAsRead,
} from '../student/api.ts';
import { formatDateTime } from '../student/format.ts';
import type { NotificationPageResponse } from '../student/types.ts';

const PAGE_SIZE = 10;

interface NotificationsViewState {
  academyId: string;
  data: NotificationPageResponse | null;
  unreadCount: number | null;
  error: string | null;
}

/** Caixa de entrada de notificações internas da Área do Aluno (NOT-02, ALP-10). */
export function StudentNotificationsPage() {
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

  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [reloadKey, setReloadKey] = useState(0);
  const [viewState, setViewState] = useState<NotificationsViewState | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | 'all' | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const mountedRef = useRef(true);
  const activeAcademyIdRef = useRef<string | null>(activeAcademyId);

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
    setUnreadOnly(false);
    setPage(0);
    setActionError(null);
    setStatusMessage(null);
  }, [activeAcademyId]);

  useEffect(() => {
    if (!accessToken || !activeAcademyId) {
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    const requestCtx = {
      accessToken,
      academyId: activeAcademyId,
      signal: controller.signal,
    };
    setIsLoading(true);

    const unreadCountPromise = fetchUnreadNotificationsCount(requestCtx)
      .then((res) => res.unreadCount)
      .catch((error: unknown) => {
        if (error instanceof ApiError && error.status === 401) {
          throw error;
        }
        if (controller.signal.aborted || isAbortError(error)) {
          throw error;
        }
        return null;
      });

    Promise.all([
      fetchNotifications(requestCtx, { unreadOnly, page, size: PAGE_SIZE }),
      unreadCountPromise,
    ])
      .then(([data, unreadCount]) => {
        if (controller.signal.aborted) {
          return;
        }
        if (data.items.length === 0 && data.totalPages > 0 && page >= data.totalPages) {
          setPage(data.totalPages - 1);
          return;
        }
        setViewState({
          academyId: activeAcademyId,
          data,
          unreadCount,
          error: null,
        });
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
          data: null,
          unreadCount: null,
          error:
            error instanceof ApiError
              ? error.message
              : 'Não foi possível carregar suas notificações.',
        });
        setIsLoading(false);
      });

    return () => {
      controller.abort();
    };
  }, [
    accessToken,
    activeAcademyId,
    unreadOnly,
    page,
    reloadKey,
    clearSession,
    navigate,
  ]);

  async function handleMarkAsRead(notificationId: string) {
    if (!accessToken || !activeAcademyId || busyId !== null) {
      return;
    }
    const requestAcademyId = activeAcademyId;
    setBusyId(notificationId);
    setActionError(null);
    setStatusMessage(null);
    try {
      await markNotificationAsRead(
        { accessToken, academyId: requestAcademyId },
        notificationId,
      );
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      setStatusMessage('Notificação marcada como lida.');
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
          : 'Não foi possível marcar a notificação como lida.',
      );
    } finally {
      if (mountedRef.current && activeAcademyIdRef.current === requestAcademyId) {
        setBusyId(null);
      }
    }
  }

  async function handleMarkAllAsRead() {
    if (!accessToken || !activeAcademyId || busyId !== null) {
      return;
    }
    const requestAcademyId = activeAcademyId;
    setBusyId('all');
    setActionError(null);
    setStatusMessage(null);
    try {
      await markAllNotificationsAsRead({
        accessToken,
        academyId: requestAcademyId,
      });
      if (!mountedRef.current || activeAcademyIdRef.current !== requestAcademyId) {
        return;
      }
      setStatusMessage('Todas as notificações foram marcadas como lidas.');
      setPage(0);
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
          : 'Não foi possível marcar todas as notificações como lidas.',
      );
    } finally {
      if (mountedRef.current && activeAcademyIdRef.current === requestAcademyId) {
        setBusyId(null);
      }
    }
  }

  function handleRetry() {
    setViewState(null);
    setActionError(null);
    setStatusMessage(null);
    setReloadKey((current) => current + 1);
  }

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  const currentView =
    viewState && viewState.academyId === activeAcademyId ? viewState : null;
  const pageData = currentView?.data ?? null;
  const hasUnread =
    currentView?.unreadCount !== null && currentView?.unreadCount !== undefined
      ? currentView.unreadCount > 0
      : Boolean(pageData?.items.some((item) => item.readAt === null));

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-col gap-3 px-4 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-4 sm:px-6 sm:py-5">
          <div className="min-w-0">
            <Link
              to={ROUTES.student}
              className="inline-flex min-h-11 items-center text-xs font-semibold tracking-wide text-slate-500 uppercase hover:text-slate-900 sm:min-h-0"
            >
              ← Voltar ao painel
            </Link>
            <h1 className="mt-0.5 break-words text-xl font-bold tracking-tight text-slate-900 sm:mt-1 sm:text-2xl">
              Notificações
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
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div
            role="group"
            aria-label="Filtrar notificações"
            className="flex items-center gap-2"
          >
            <button
              type="button"
              aria-pressed={!unreadOnly}
              onClick={() => {
                setUnreadOnly(false);
                setPage(0);
              }}
              className={`min-h-11 rounded-lg px-3.5 py-2 text-xs font-semibold transition sm:min-h-0 sm:py-1.5 ${
                !unreadOnly
                  ? 'bg-slate-900 text-white'
                  : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-100'
              }`}
            >
              Todas
            </button>
            <button
              type="button"
              aria-pressed={unreadOnly}
              onClick={() => {
                setUnreadOnly(true);
                setPage(0);
              }}
              className={`min-h-11 rounded-lg px-3.5 py-2 text-xs font-semibold transition sm:min-h-0 sm:py-1.5 ${
                unreadOnly
                  ? 'bg-slate-900 text-white'
                  : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-100'
              }`}
            >
              Não lidas
            </button>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Link
              to={ROUTES.studentReminders}
              className="inline-flex min-h-11 items-center rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-100 sm:min-h-0 sm:py-1.5"
            >
              Configurar lembretes
            </Link>
            <button
              type="button"
              disabled={busyId !== null || !hasUnread}
              onClick={() => void handleMarkAllAsRead()}
              className="min-h-11 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-0 sm:py-1.5"
            >
              {busyId === 'all' ? 'Salvando...' : 'Marcar todas como lidas'}
            </button>
          </div>
        </div>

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

        {isLoading && !currentView && (
          <div
            role="status"
            className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600 shadow-sm"
          >
            Carregando notificações...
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
              onClick={handleRetry}
              className="min-h-11 shrink-0 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 transition hover:bg-red-100 sm:min-h-0 sm:px-3 sm:py-1.5"
            >
              Tentar novamente
            </button>
          </div>
        )}

        {pageData && !currentView?.error && (
          <section
            aria-label="Lista de notificações"
            aria-busy={isLoading}
            className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"
          >
            {isLoading && (
              <p role="status" className="mb-3 text-xs font-medium text-slate-600">
                Atualizando...
              </p>
            )}

            {pageData.items.length === 0 ? (
              <div className="rounded-xl border border-dashed border-slate-300 bg-slate-50 p-6 text-center text-sm text-slate-600">
                {unreadOnly
                  ? 'Nenhuma notificação não lida no momento.'
                  : 'Você ainda não recebeu nenhuma notificação.'}
              </div>
            ) : (
              <ul className="divide-y divide-slate-100">
                {pageData.items.map((item) => {
                  const isUnread = item.readAt === null;
                  return (
                    <li
                      key={item.id}
                      className={`-mx-2 flex flex-col gap-2 rounded-xl px-2 py-4 sm:flex-row sm:items-start sm:justify-between ${
                        isUnread ? 'bg-white' : 'bg-slate-50/70'
                      }`}
                    >
                      <div className="min-w-0 space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <h2
                            className={`break-words text-sm text-slate-900 ${
                              isUnread ? 'font-semibold' : 'font-medium'
                            }`}
                          >
                            {item.title}
                          </h2>
                          {isUnread && (
                            <span className="inline-flex rounded-full bg-slate-900 px-2 py-0.5 text-[10px] font-semibold text-white">
                              Nova
                            </span>
                          )}
                        </div>
                        <p className="break-words text-sm text-slate-700">
                          {item.message}
                        </p>
                        <p className="text-xs text-slate-600">
                          {formatDateTime(item.createdAt)}
                        </p>
                      </div>

                      <div className="flex shrink-0 flex-wrap items-center gap-2">
                        {item.referenceType === 'WORKOUT_PLAN' && (
                          <Link
                            to={ROUTES.studentWorkoutPlan}
                            className="inline-flex min-h-11 items-center text-xs font-semibold text-slate-900 underline decoration-slate-300 underline-offset-4 hover:decoration-slate-900 sm:min-h-0"
                          >
                            Ver ficha →
                          </Link>
                        )}
                        {isUnread && (
                          <button
                            type="button"
                            disabled={busyId !== null}
                            onClick={() => void handleMarkAsRead(item.id)}
                            className="min-h-11 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:opacity-50 sm:min-h-0 sm:px-2.5 sm:py-1"
                          >
                            {busyId === item.id
                              ? 'Salvando...'
                              : 'Marcar como lida'}
                          </button>
                        )}
                      </div>
                    </li>
                  );
                })}
              </ul>
            )}

            {(page > 0 || pageData.totalPages > 1) && (
              <nav
                aria-label="Paginação de notificações"
                className="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-4 text-sm"
              >
                <button
                  type="button"
                  disabled={page <= 0 || isLoading}
                  onClick={() => setPage((current) => Math.max(0, current - 1))}
                  className="min-h-11 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-0 sm:px-3 sm:py-1.5"
                >
                  ← Anterior
                </button>
                <span className="text-xs text-slate-600">
                  Página {pageData.page + 1} de {Math.max(1, pageData.totalPages)}
                </span>
                <button
                  type="button"
                  disabled={page + 1 >= pageData.totalPages || isLoading}
                  onClick={() => setPage((current) => current + 1)}
                  className="min-h-11 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-0 sm:px-3 sm:py-1.5"
                >
                  Próxima →
                </button>
              </nav>
            )}
          </section>
        )}
      </main>
    </div>
  );
}
