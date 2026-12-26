import { useCallback, useEffect, useState } from 'react';
import {
  deactivateAdminUser,
  listAcademies,
  listAdminUsers,
  listGlobalAuditEvents,
  reactivateAdminUser,
} from '../admin/api.ts';
import {
  AUDIT_ACTION_LABELS,
  AUDIT_ACTION_OPTIONS,
  AUDIT_ORIGIN_LABELS,
  AUDIT_TARGET_LABELS,
  AUDIT_TARGET_OPTIONS,
  formatAdminDateTime,
  shortenId,
  USER_STATUS_META,
} from '../admin/format.ts';
import type {
  AcademyResponse,
  AdminUserPageResponse,
  AdminUserResponse,
  AdministrativeAction,
  AdministrativeAuditEventPageResponse,
  AuditTargetType,
  UserStatus,
} from '../admin/types.ts';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { ROUTES } from '../auth/authorization.ts';
import { Badge } from '../components/ui/Badge.tsx';
import { Breadcrumbs } from '../components/ui/Breadcrumbs.tsx';
import { Button } from '../components/ui/Button.tsx';
import { EmptyState } from '../components/ui/EmptyState.tsx';
import { ErrorState } from '../components/ui/ErrorState.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { inputClasses } from '../components/ui/FormField.tsx';
import { LoadingState } from '../components/ui/LoadingState.tsx';

type SectionTab = 'users' | 'audit';

export function AdminUsersAuditPage() {
  const { user: currentUser, accessToken, clearSession } = useAuth();
  const [activeTab, setActiveTab] = useState<SectionTab>('users');

  const [userStatusFilter, setUserStatusFilter] = useState<UserStatus | ''>('');
  const [usersPageIndex, setUsersPageIndex] = useState(0);
  const [usersPage, setUsersPage] = useState<AdminUserPageResponse | null>(null);
  const [usersLoading, setUsersLoading] = useState(true);
  const [usersError, setUsersError] = useState<string | null>(null);
  const [usersReloadKey, setUsersReloadKey] = useState(0);
  const [busyUserId, setBusyUserId] = useState<string | null>(null);
  const [confirmToggleUserId, setConfirmToggleUserId] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);

  const [academies, setAcademies] = useState<AcademyResponse[]>([]);
  const [auditAcademyFilter, setAuditAcademyFilter] = useState('');
  const [auditTargetFilter, setAuditTargetFilter] = useState<AuditTargetType | ''>('');
  const [auditActionFilter, setAuditActionFilter] = useState<AdministrativeAction | ''>('');
  const [auditPageIndex, setAuditPageIndex] = useState(0);
  const [auditPage, setAuditPage] = useState<AdministrativeAuditEventPageResponse | null>(null);
  const [auditLoading, setAuditLoading] = useState(false);
  const [auditError, setAuditError] = useState<string | null>(null);
  const [auditReloadKey, setAuditReloadKey] = useState(0);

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
    if (!accessToken || activeTab !== 'users') {
      return;
    }

    const controller = new AbortController();
    setUsersLoading(true);
    setUsersError(null);

    listAdminUsers(
      { accessToken, signal: controller.signal },
      {
        status: userStatusFilter || null,
        page: usersPageIndex,
        size: 20,
      },
    )
      .then((data) => {
        if (!controller.signal.aborted) {
          setUsersPage(data);
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar as contas de usuário.',
        );
        if (message && !controller.signal.aborted) {
          setUsersError(message);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setUsersLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeTab, handleUnauthorizedOrError, userStatusFilter, usersPageIndex, usersReloadKey]);

  useEffect(() => {
    if (!accessToken || activeTab !== 'audit' || academies.length > 0) {
      return;
    }

    const controller = new AbortController();
    listAcademies({ accessToken, signal: controller.signal })
      .then((academiesData) => {
        if (!controller.signal.aborted) {
          setAcademies(academiesData);
        }
      })
      .catch((error: unknown) => {
        handleUnauthorizedOrError(
          error,
          'Não foi possível carregar o filtro de academias.',
        );
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, academies.length, activeTab, handleUnauthorizedOrError]);

  useEffect(() => {
    if (!accessToken || activeTab !== 'audit') {
      return;
    }

    const controller = new AbortController();
    setAuditLoading(true);
    setAuditError(null);

    listGlobalAuditEvents(
      { accessToken, signal: controller.signal },
      {
        academyId: auditAcademyFilter || null,
        targetType: auditTargetFilter || null,
        action: auditActionFilter || null,
        page: auditPageIndex,
        size: 20,
      },
    )
      .then((eventsData) => {
        if (!controller.signal.aborted) {
          setAuditPage(eventsData);
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar os eventos de auditoria.',
        );
        if (message && !controller.signal.aborted) {
          setAuditError(message);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setAuditLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [
    accessToken,
    activeTab,
    auditAcademyFilter,
    auditActionFilter,
    auditPageIndex,
    auditReloadKey,
    auditTargetFilter,
    handleUnauthorizedOrError,
  ]);

  async function handleToggleUserStatus(account: AdminUserResponse) {
    if (!accessToken || busyUserId) {
      return;
    }
    setBusyUserId(account.id);
    setConfirmToggleUserId(null);
    setFeedback(null);

    try {
      const updated =
        account.status === 'ACTIVE'
          ? await deactivateAdminUser({ accessToken }, account.id)
          : await reactivateAdminUser({ accessToken }, account.id);
      setFeedback({
        variant: 'success',
        message:
          updated.status === 'ACTIVE'
            ? `Conta de "${updated.name}" reativada.`
            : `Conta de "${updated.name}" desativada. Sessões ativas foram revogadas imediatamente.`,
      });
      setUsersReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível alterar o status da conta.',
      );
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyUserId(null);
    }
  }

  return (
    <section className="mx-auto max-w-6xl space-y-6">
      <Breadcrumbs
        items={[
          { label: 'Visão geral', to: ROUTES.admin },
          { label: 'Contas e auditoria' },
        ]}
      />

      <header>
        <h1 className="text-2xl font-bold tracking-tight text-ink">
          Contas e auditoria
        </h1>
        <p className="mt-1 text-sm text-ink-muted">
          Ativação/desativação global de contas de acesso e trilha de auditoria sem PII.
        </p>
      </header>

      <div
        role="tablist"
        aria-label="Seções de contas e auditoria"
        className="flex flex-wrap gap-2 border-b border-border-default pb-3"
      >
        <Button
          id="admin-tab-users"
          role="tab"
          aria-selected={activeTab === 'users'}
          aria-controls="admin-panel-users"
          variant={activeTab === 'users' ? 'primary' : 'secondary'}
          size="sm"
          onClick={() => setActiveTab('users')}
        >
          Contas de usuário
        </Button>
        <Button
          id="admin-tab-audit"
          role="tab"
          aria-selected={activeTab === 'audit'}
          aria-controls="admin-panel-audit"
          variant={activeTab === 'audit' ? 'primary' : 'secondary'}
          size="sm"
          onClick={() => setActiveTab('audit')}
        >
          Auditoria global
        </Button>
      </div>

      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {activeTab === 'users' ? (
        <div
          id="admin-panel-users"
          role="tabpanel"
          aria-labelledby="admin-tab-users"
          className="space-y-4"
        >
          <div className="flex flex-wrap gap-2" role="group" aria-label="Filtrar contas por status">
            {(
              [
                { key: '', label: 'Todas' },
                { key: 'ACTIVE', label: 'Ativas' },
                { key: 'INACTIVE', label: 'Inativas' },
                { key: 'PENDING_ACTIVATION', label: 'Pendentes' },
              ] as const
            ).map((item) => (
              <Button
                key={item.key || 'ALL'}
                size="sm"
                variant={userStatusFilter === item.key ? 'primary' : 'secondary'}
                aria-pressed={userStatusFilter === item.key}
                onClick={() => {
                  setUserStatusFilter(item.key);
                  setUsersPageIndex(0);
                }}
              >
                {item.label}
              </Button>
            ))}
          </div>

          {usersLoading ? (
            <LoadingState message="Carregando contas de usuário..." />
          ) : usersError ? (
            <ErrorState
              message={usersError}
              onRetry={() => setUsersReloadKey((prev) => prev + 1)}
              retryAriaLabel="Tentar carregar contas novamente"
            />
          ) : !usersPage || usersPage.items.length === 0 ? (
            <EmptyState
              title="Nenhuma conta encontrada"
              description="Tente alterar o filtro de status para visualizar outras contas."
            />
          ) : (
            <div className="space-y-4">
              <div className="overflow-x-auto rounded-2xl border border-border-default bg-surface shadow-sm">
                <table className="w-full min-w-[44rem] border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-border-default text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                      <th className="px-4 py-3">Usuário</th>
                      <th className="px-4 py-3">Status</th>
                      <th className="px-4 py-3">Perfil</th>
                      <th className="px-4 py-3">Criada em</th>
                      <th className="px-4 py-3 text-right">Ações</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border-default">
                    {usersPage.items.map((account) => {
                      const statusMeta = USER_STATUS_META[account.status];
                      const isSelf = currentUser?.id === account.id;
                      const isPending = account.status === 'PENDING_ACTIVATION';
                      return (
                        <tr key={account.id}>
                          <td className="px-4 py-3">
                            <p className="break-words font-semibold text-ink">{account.name}</p>
                            <p className="break-words text-xs text-ink-muted">{account.email}</p>
                          </td>
                          <td className="px-4 py-3">
                            <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                          </td>
                          <td className="px-4 py-3">
                            {account.platformAdmin ? (
                              <Badge variant="neutral">Admin global</Badge>
                            ) : (
                              <span className="text-xs text-ink-muted">Membro de academia</span>
                            )}
                          </td>
                          <td className="px-4 py-3 whitespace-nowrap text-xs text-ink-muted">
                            {formatAdminDateTime(account.createdAt)}
                          </td>
                          <td className="px-4 py-3 text-right">
                            {isSelf ? (
                              <span className="text-xs text-ink-subtle">Sua conta</span>
                            ) : isPending ? (
                              <span className="text-xs text-ink-subtle">Aguardando convite</span>
                            ) : confirmToggleUserId === account.id ? (
                              <div className="inline-flex flex-wrap justify-end gap-2">
                                <Button
                                  size="sm"
                                  variant={account.status === 'ACTIVE' ? 'danger' : 'primary'}
                                  disabled={busyUserId === account.id}
                                  onClick={() => handleToggleUserStatus(account)}
                                >
                                  {account.status === 'ACTIVE'
                                    ? 'Confirmar desativação'
                                    : 'Confirmar reativação'}
                                </Button>
                                <Button
                                  size="sm"
                                  variant="ghost"
                                  onClick={() => setConfirmToggleUserId(null)}
                                >
                                  Cancelar
                                </Button>
                              </div>
                            ) : (
                              <Button
                                size="sm"
                                variant={account.status === 'ACTIVE' ? 'ghost' : 'secondary'}
                                disabled={busyUserId === account.id}
                                onClick={() => setConfirmToggleUserId(account.id)}
                              >
                                {account.status === 'ACTIVE' ? 'Desativar' : 'Reativar'}
                              </Button>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-ink-muted">
                <span>
                  Página {usersPage.page + 1} de {Math.max(usersPage.totalPages, 1)} (
                  {usersPage.totalElements} contas)
                </span>
                <div className="flex gap-2">
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={usersPage.page <= 0}
                    onClick={() => setUsersPageIndex((prev) => Math.max(prev - 1, 0))}
                  >
                    Anterior
                  </Button>
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={usersPage.page + 1 >= usersPage.totalPages}
                    onClick={() => setUsersPageIndex((prev) => prev + 1)}
                  >
                    Próxima
                  </Button>
                </div>
              </div>
            </div>
          )}
        </div>
      ) : (
        <div
          id="admin-panel-audit"
          role="tabpanel"
          aria-labelledby="admin-tab-audit"
          className="space-y-4"
        >
          <div className="grid gap-3 rounded-2xl border border-border-default bg-surface p-4 sm:grid-cols-3">
            <div>
              <label htmlFor="audit-academy-filter" className="block text-xs font-semibold text-ink">
                Academia
              </label>
              <select
                id="audit-academy-filter"
                value={auditAcademyFilter}
                onChange={(e) => {
                  setAuditAcademyFilter(e.target.value);
                  setAuditPageIndex(0);
                }}
                className={inputClasses(false)}
              >
                <option value="">Todas (incl. globais)</option>
                {academies.map((academy) => (
                  <option key={academy.id} value={academy.id}>
                    {academy.name}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="audit-target-filter" className="block text-xs font-semibold text-ink">
                Recurso
              </label>
              <select
                id="audit-target-filter"
                value={auditTargetFilter}
                onChange={(e) => {
                  setAuditTargetFilter(e.target.value as AuditTargetType | '');
                  setAuditPageIndex(0);
                }}
                className={inputClasses(false)}
              >
                <option value="">Todos</option>
                {AUDIT_TARGET_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="audit-action-filter" className="block text-xs font-semibold text-ink">
                Ação
              </label>
              <select
                id="audit-action-filter"
                value={auditActionFilter}
                onChange={(e) => {
                  setAuditActionFilter(e.target.value as AdministrativeAction | '');
                  setAuditPageIndex(0);
                }}
                className={inputClasses(false)}
              >
                <option value="">Todas</option>
                {AUDIT_ACTION_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {auditLoading ? (
            <LoadingState message="Carregando trilha de auditoria..." />
          ) : auditError ? (
            <ErrorState
              message={auditError}
              onRetry={() => setAuditReloadKey((prev) => prev + 1)}
              retryAriaLabel="Tentar carregar auditoria novamente"
            />
          ) : !auditPage || auditPage.items.length === 0 ? (
            <EmptyState
              title="Nenhum evento encontrado"
              description="Ajuste os filtros acima para consultar outros registros de auditoria."
            />
          ) : (
            <div className="space-y-4">
              <div className="overflow-x-auto rounded-2xl border border-border-default bg-surface shadow-sm">
                <table className="w-full min-w-[48rem] border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-border-default text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                      <th className="px-4 py-3">Data</th>
                      <th className="px-4 py-3">Ação</th>
                      <th className="px-4 py-3">Recurso</th>
                      <th className="px-4 py-3">Origem</th>
                      <th className="px-4 py-3">Academia</th>
                      <th className="px-4 py-3">Ator</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border-default">
                    {auditPage.items.map((event) => (
                      <tr key={event.id}>
                        <td className="px-4 py-3 whitespace-nowrap text-xs text-ink-muted">
                          {formatAdminDateTime(event.occurredAt)}
                        </td>
                        <td className="px-4 py-3 font-medium text-ink">
                          {AUDIT_ACTION_LABELS[event.action]}
                        </td>
                        <td className="px-4 py-3 text-ink-muted">
                          {AUDIT_TARGET_LABELS[event.targetType]}
                        </td>
                        <td className="px-4 py-3 text-ink-muted">
                          {AUDIT_ORIGIN_LABELS[event.origin]}
                        </td>
                        <td className="px-4 py-3 font-mono text-xs text-ink-subtle">
                          {shortenId(event.academyId)}
                        </td>
                        <td className="px-4 py-3 font-mono text-xs text-ink-subtle">
                          {shortenId(event.actorUserId)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-ink-muted">
                <span>
                  Página {auditPage.page + 1} de {Math.max(auditPage.totalPages, 1)} (
                  {auditPage.totalElements} eventos)
                </span>
                <div className="flex gap-2">
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={auditPage.page <= 0}
                    onClick={() => setAuditPageIndex((prev) => Math.max(prev - 1, 0))}
                  >
                    Anterior
                  </Button>
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={auditPage.page + 1 >= auditPage.totalPages}
                    onClick={() => setAuditPageIndex((prev) => prev + 1)}
                  >
                    Próxima
                  </Button>
                </div>
              </div>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
