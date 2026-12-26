import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  cancelSubscription,
  confirmSubscriptionPayment,
  createSubscription,
  expireOverdueSubscriptions,
  getCommercialReportSummary,
  listAcademies,
  listPlans,
  listSubscriptions,
  markSubscriptionPastDue,
} from '../admin/api.ts';
import {
  formatAdminDateTime,
  formatPriceBrl,
  shortenId,
  SUBSCRIPTION_STATUS_META,
} from '../admin/format.ts';
import type {
  AcademyResponse,
  CommercialReportResponse,
  PlanResponse,
  SubscriptionPageResponse,
  SubscriptionResponse,
  SubscriptionStatus,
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
import { FormField, inputClasses } from '../components/ui/FormField.tsx';
import { buildDescribedBy } from '../components/ui/formValidation.ts';
import { LoadingState } from '../components/ui/LoadingState.tsx';

type SectionTab = 'subscriptions' | 'reports';

export function AdminSubscriptionsPage() {
  const { accessToken, clearSession } = useAuth();
  const [activeTab, setActiveTab] = useState<SectionTab>('subscriptions');

  const [statusFilter, setStatusFilter] = useState<SubscriptionStatus | ''>('');
  const [academyFilter, setAcademyFilter] = useState('');
  const [pageIndex, setPageIndex] = useState(0);
  const [pageData, setPageData] = useState<SubscriptionPageResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [listError, setListError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [report, setReport] = useState<CommercialReportResponse | null>(null);
  const [reportLoading, setReportLoading] = useState(false);
  const [reportError, setReportError] = useState<string | null>(null);
  const [reportReloadKey, setReportReloadKey] = useState(0);
  const [graceDays, setGraceDays] = useState('15');
  const [confirmExpire, setConfirmExpire] = useState(false);
  const [isExpiring, setIsExpiring] = useState(false);

  const [academies, setAcademies] = useState<AcademyResponse[]>([]);
  const [plans, setPlans] = useState<PlanResponse[]>([]);
  const [referenceError, setReferenceError] = useState<string | null>(null);

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [newAcademyId, setNewAcademyId] = useState('');
  const [newPlanId, setNewPlanId] = useState('');
  const [formErrors, setFormErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [isCreating, setIsCreating] = useState(false);

  const [busySubId, setBusySubId] = useState<string | null>(null);
  const [confirmCancelId, setConfirmCancelId] = useState<string | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [feedback, setFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);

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
      return;
    }
    const controller = new AbortController();
    Promise.all([
      listAcademies({ accessToken, signal: controller.signal }),
      listPlans({ accessToken, signal: controller.signal }),
    ])
      .then(([academiesData, plansData]) => {
        if (!controller.signal.aborted) {
          setAcademies(academiesData);
          setPlans(plansData);
          setReferenceError(null);
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar academias e planos.',
        );
        if (message && !controller.signal.aborted) {
          setReferenceError(message);
        }
      });
    return () => {
      controller.abort();
    };
  }, [accessToken, handleUnauthorizedOrError]);

  useEffect(() => {
    if (!accessToken || activeTab !== 'subscriptions') {
      return;
    }
    const controller = new AbortController();
    setIsLoading(true);
    setListError(null);

    listSubscriptions(
      { accessToken, signal: controller.signal },
      {
        academyId: academyFilter || null,
        status: statusFilter || null,
        page: pageIndex,
        size: 20,
      },
    )
      .then((data) => {
        if (!controller.signal.aborted) {
          setPageData(data);
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar as assinaturas.',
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
  }, [
    accessToken,
    academyFilter,
    activeTab,
    handleUnauthorizedOrError,
    pageIndex,
    reloadKey,
    statusFilter,
  ]);

  useEffect(() => {
    if (!accessToken || activeTab !== 'reports') {
      return;
    }
    const controller = new AbortController();
    setReportLoading(true);
    setReportError(null);

    getCommercialReportSummary({ accessToken, signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) {
          setReport(data);
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar os relatórios comerciais.',
        );
        if (message && !controller.signal.aborted) {
          setReportError(message);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setReportLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, activeTab, handleUnauthorizedOrError, reportReloadKey]);

  const academyNameById = new Map(academies.map((a) => [a.id, a.name]));
  const planNameById = new Map(plans.map((p) => [p.id, `${p.name} (${p.code})`]));
  const activePlans = plans.filter((p) => p.active);

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || isCreating) {
      return;
    }
    const errors: Record<string, string> = {};
    if (!newAcademyId) {
      errors.academyId = 'Selecione uma academia.';
    }
    if (!newPlanId) {
      errors.planId = 'Selecione um plano ativo.';
    }
    if (Object.keys(errors).length > 0) {
      setFormErrors(errors);
      setFormError(null);
      return;
    }

    setIsCreating(true);
    setFormErrors({});
    setFormError(null);
    setFeedback(null);

    try {
      const created = await createSubscription(
        { accessToken },
        newAcademyId,
        newPlanId,
      );
      setIsFormOpen(false);
      setNewAcademyId('');
      setNewPlanId('');
      setPageIndex(0);
      setConfirmCancelId(null);
      setFeedback({
        variant: 'success',
        message: `Assinatura ${shortenId(created.id)} criada (${created.gatewayProvider}). Aguardando confirmação de pagamento.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível criar a assinatura.',
      );
      if (message) {
        setFormError(message);
      }
    } finally {
      setIsCreating(false);
    }
  }

  async function handleMarkPastDue(sub: SubscriptionResponse) {
    if (!accessToken || busySubId) {
      return;
    }
    setBusySubId(sub.id);
    setFeedback(null);
    try {
      await markSubscriptionPastDue({ accessToken }, sub.id);
      setFeedback({
        variant: 'success',
        message: `Assinatura ${shortenId(sub.id)} marcada como inadimplente.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível marcar a assinatura como inadimplente.',
      );
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setBusySubId(null);
    }
  }

  async function handleConfirmPayment(sub: SubscriptionResponse) {
    if (!accessToken || busySubId) {
      return;
    }
    setBusySubId(sub.id);
    setFeedback(null);
    try {
      await confirmSubscriptionPayment({ accessToken }, sub.id);
      setFeedback({
        variant: 'success',
        message: `Pagamento confirmado para ${shortenId(sub.id)}. Plano sincronizado com a academia.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível confirmar o pagamento.',
      );
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setBusySubId(null);
    }
  }

  async function handleCancel(sub: SubscriptionResponse) {
    if (!accessToken || busySubId) {
      return;
    }
    setBusySubId(sub.id);
    setConfirmCancelId(null);
    setFeedback(null);
    try {
      await cancelSubscription({ accessToken }, sub.id, cancelReason);
      setCancelReason('');
      setFeedback({
        variant: 'success',
        message: `Assinatura ${shortenId(sub.id)} cancelada. Os dados da academia foram preservados.`,
      });
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível cancelar a assinatura.',
      );
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setBusySubId(null);
    }
  }

  async function handleExpireOverdue() {
    if (!accessToken || isExpiring) {
      return;
    }
    const parsedDays = Number(graceDays);
    if (!Number.isInteger(parsedDays) || parsedDays < 1 || parsedDays > 90) {
      setFeedback({
        variant: 'error',
        message: 'Informe uma tolerância entre 1 e 90 dias.',
      });
      return;
    }
    setIsExpiring(true);
    setConfirmExpire(false);
    setFeedback(null);
    try {
      const res = await expireOverdueSubscriptions({ accessToken }, parsedDays);
      setFeedback({
        variant: 'success',
        message: `${res.expiredCount} assinatura(s) inadimplente(s) expirada(s) (tolerância: ${res.graceDays} dias).`,
      });
      setReloadKey((prev) => prev + 1);
      setReportReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível expirar assinaturas vencidas.',
      );
      if (message) {
        setFeedback({ variant: 'error', message });
      }
    } finally {
      setIsExpiring(false);
    }
  }

  return (
    <section className="mx-auto max-w-6xl space-y-6">
      <Breadcrumbs
        items={[
          { label: 'Visão geral', to: ROUTES.admin },
          { label: 'Assinaturas' },
        ]}
      />

      <header className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">
            Assinaturas
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Gestão de cobrança SaaS, inadimplência, cancelamento seguro e relatórios comerciais.
          </p>
        </div>
        {activeTab === 'subscriptions' && (
          <Button
            onClick={() => {
              setIsFormOpen((prev) => !prev);
              setFormErrors({});
              setFormError(null);
            }}
          >
            {isFormOpen ? 'Fechar formulário' : 'Nova assinatura'}
          </Button>
        )}
      </header>

      <div
        role="tablist"
        aria-label="Seções de assinaturas e relatórios"
        className="flex flex-wrap gap-2 border-b border-border-default pb-3"
      >
        <Button
          id="billing-tab-subscriptions"
          role="tab"
          aria-selected={activeTab === 'subscriptions'}
          aria-controls="billing-panel-subscriptions"
          variant={activeTab === 'subscriptions' ? 'primary' : 'secondary'}
          size="sm"
          onClick={() => setActiveTab('subscriptions')}
        >
          Assinaturas
        </Button>
        <Button
          id="billing-tab-reports"
          role="tab"
          aria-selected={activeTab === 'reports'}
          aria-controls="billing-panel-reports"
          variant={activeTab === 'reports' ? 'primary' : 'secondary'}
          size="sm"
          onClick={() => setActiveTab('reports')}
        >
          Relatórios comerciais
        </Button>
      </div>

      {referenceError && <FormAlert variant="error">{referenceError}</FormAlert>}
      {feedback && <FormAlert variant={feedback.variant}>{feedback.message}</FormAlert>}

      {activeTab === 'subscriptions' ? (
        <div
          id="billing-panel-subscriptions"
          role="tabpanel"
          aria-labelledby="billing-tab-subscriptions"
          className="space-y-6"
        >
          {isFormOpen && (
            <section
              aria-labelledby="sub-form-heading"
              className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
            >
              <h2 id="sub-form-heading" className="mb-4 text-lg font-semibold text-ink">
                Abrir nova assinatura
              </h2>
              <form onSubmit={handleCreate} noValidate className="space-y-4">
                {formError && <FormAlert variant="error">{formError}</FormAlert>}
                <div className="grid gap-4 sm:grid-cols-2">
                  <FormField
                    id="sub-academy"
                    label="Academia"
                    required
                    error={formErrors.academyId}
                  >
                    <select
                      id="sub-academy"
                      value={newAcademyId}
                      onChange={(e) => {
                        setNewAcademyId(e.target.value);
                        setFormErrors((prev) => ({ ...prev, academyId: '' }));
                      }}
                      aria-required="true"
                      aria-invalid={Boolean(formErrors.academyId)}
                      aria-describedby={buildDescribedBy(
                        formErrors.academyId && 'sub-academy-error',
                      )}
                      className={inputClasses(Boolean(formErrors.academyId))}
                    >
                      <option value="">Selecione...</option>
                      {academies
                        .filter((a) => a.active)
                        .map((academy) => (
                          <option key={academy.id} value={academy.id}>
                            {academy.name}
                          </option>
                        ))}
                    </select>
                  </FormField>

                  <FormField
                    id="sub-plan"
                    label="Plano ativo"
                    required
                    error={formErrors.planId}
                  >
                    <select
                      id="sub-plan"
                      value={newPlanId}
                      onChange={(e) => {
                        setNewPlanId(e.target.value);
                        setFormErrors((prev) => ({ ...prev, planId: '' }));
                      }}
                      aria-required="true"
                      aria-invalid={Boolean(formErrors.planId)}
                      aria-describedby={buildDescribedBy(
                        formErrors.planId && 'sub-plan-error',
                      )}
                      className={inputClasses(Boolean(formErrors.planId))}
                    >
                      <option value="">Selecione...</option>
                      {activePlans.map((plan) => (
                        <option key={plan.id} value={plan.id}>
                          {plan.name} — {formatPriceBrl(plan.monthlyPriceBrl)}/mês
                        </option>
                      ))}
                    </select>
                  </FormField>
                </div>
                <div className="flex justify-end gap-2">
                  <Button variant="secondary" onClick={() => setIsFormOpen(false)}>
                    Cancelar
                  </Button>
                  <Button type="submit" disabled={isCreating}>
                    {isCreating ? 'Criando...' : 'Criar assinatura'}
                  </Button>
                </div>
              </form>
            </section>
          )}

          <div className="grid gap-3 rounded-2xl border border-border-default bg-surface p-4 sm:grid-cols-3">
            <div>
              <label htmlFor="sub-academy-filter" className="block text-xs font-semibold text-ink">
                Filtrar por academia
              </label>
              <select
                id="sub-academy-filter"
                value={academyFilter}
                onChange={(e) => {
                  setAcademyFilter(e.target.value);
                  setPageIndex(0);
                  setConfirmCancelId(null);
                }}
                className={inputClasses(false)}
              >
                <option value="">Todas</option>
                {academies.map((academy) => (
                  <option key={academy.id} value={academy.id}>
                    {academy.name}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="sub-status-filter" className="block text-xs font-semibold text-ink">
                Filtrar por status
              </label>
              <select
                id="sub-status-filter"
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value as SubscriptionStatus | '');
                  setPageIndex(0);
                  setConfirmCancelId(null);
                }}
                className={inputClasses(false)}
              >
                <option value="">Todos</option>
                {(Object.keys(SUBSCRIPTION_STATUS_META) as SubscriptionStatus[]).map(
                  (status) => (
                    <option key={status} value={status}>
                      {SUBSCRIPTION_STATUS_META[status].label}
                    </option>
                  ),
                )}
              </select>
            </div>

            <div className="flex items-end gap-2">
              <div className="flex-1">
                <label htmlFor="sub-grace-days" className="block text-xs font-semibold text-ink">
                  Tolerância (dias)
                </label>
                <input
                  id="sub-grace-days"
                  type="number"
                  min={1}
                  max={90}
                  value={graceDays}
                  onChange={(e) => setGraceDays(e.target.value)}
                  className={inputClasses(false)}
                />
              </div>
              {confirmExpire ? (
                <div className="flex flex-wrap gap-1.5">
                  <Button
                    size="sm"
                    variant="danger"
                    disabled={isExpiring}
                    onClick={handleExpireOverdue}
                  >
                    Confirmar expiração
                  </Button>
                  <Button
                    size="sm"
                    variant="ghost"
                    onClick={() => setConfirmExpire(false)}
                  >
                    Voltar
                  </Button>
                </div>
              ) : (
                <Button
                  size="sm"
                  variant="secondary"
                  disabled={isExpiring}
                  onClick={() => setConfirmExpire(true)}
                >
                  {isExpiring ? 'Expirando...' : 'Expirar vencidas'}
                </Button>
              )}
            </div>
          </div>

          {isLoading ? (
            <LoadingState message="Carregando assinaturas..." />
          ) : listError ? (
            <ErrorState
              message={listError}
              onRetry={() => setReloadKey((prev) => prev + 1)}
              retryAriaLabel="Tentar carregar assinaturas novamente"
            />
          ) : !pageData || pageData.items.length === 0 ? (
            <EmptyState
              title="Nenhuma assinatura encontrada"
              description="Abra uma nova assinatura para uma academia ou ajuste os filtros acima."
            />
          ) : (
            <div className="space-y-4">
              <div className="overflow-x-auto rounded-2xl border border-border-default bg-surface shadow-sm">
                <table className="w-full min-w-[56rem] border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-border-default text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                      <th scope="col" className="px-4 py-3">Academia</th>
                      <th scope="col" className="px-4 py-3">Plano</th>
                      <th scope="col" className="px-4 py-3">Valor</th>
                      <th scope="col" className="px-4 py-3">Status</th>
                      <th scope="col" className="px-4 py-3">Gateway / Período</th>
                      <th scope="col" className="px-4 py-3 text-right">Ações</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border-default">
                    {pageData.items.map((sub) => {
                      const statusMeta = SUBSCRIPTION_STATUS_META[sub.status];
                      const canConfirm =
                        sub.status === 'PENDING_PAYMENT' || sub.status === 'PAST_DUE';
                      const canMarkPastDue =
                        sub.status === 'ACTIVE' || sub.status === 'PENDING_PAYMENT';
                      const canCancel =
                        sub.status === 'PENDING_PAYMENT' ||
                        sub.status === 'ACTIVE' ||
                        sub.status === 'PAST_DUE';
                      return (
                        <tr key={sub.id}>
                          <td className="px-4 py-3 font-medium text-ink">
                            {academyNameById.get(sub.academyId) ?? shortenId(sub.academyId)}
                          </td>
                          <td className="px-4 py-3 text-ink-muted">
                            {planNameById.get(sub.planId) ?? shortenId(sub.planId)}
                          </td>
                          <td className="px-4 py-3 whitespace-nowrap font-semibold text-ink">
                            {formatPriceBrl(sub.amountBrl)}
                          </td>
                          <td className="px-4 py-3">
                            <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                            {sub.status === 'PAST_DUE' && sub.pastDueSince && (
                              <p className="mt-1 text-xs text-danger-text">
                                Em atraso desde {formatAdminDateTime(sub.pastDueSince)}
                              </p>
                            )}
                            {sub.cancellationReason && (
                              <p className="mt-1 max-w-48 break-words text-xs text-ink-subtle">
                                Motivo: {sub.cancellationReason}
                              </p>
                            )}
                          </td>
                          <td className="px-4 py-3 text-xs text-ink-muted">
                            <p className="font-mono">{sub.gatewayProvider}</p>
                            <p>
                              {sub.currentPeriodEnd
                                ? `Válida até ${formatAdminDateTime(sub.currentPeriodEnd)}`
                                : 'Sem período ativo'}
                            </p>
                          </td>
                          <td className="px-4 py-3 text-right">
                            {canCancel ? (
                              confirmCancelId === sub.id ? (
                                <div className="inline-flex flex-col items-end gap-2">
                                  <input
                                    type="text"
                                    maxLength={500}
                                    placeholder="Motivo (opcional)"
                                    aria-label="Motivo do cancelamento"
                                    value={cancelReason}
                                    onChange={(e) => setCancelReason(e.target.value)}
                                    className={inputClasses(false, 'mt-0 w-48 py-1 text-xs')}
                                  />
                                  <div className="flex flex-wrap justify-end gap-2">
                                    <Button
                                      size="sm"
                                      variant="danger"
                                      disabled={busySubId === sub.id}
                                      onClick={() => handleCancel(sub)}
                                    >
                                      Confirmar cancelamento
                                    </Button>
                                    <Button
                                      size="sm"
                                      variant="ghost"
                                      onClick={() => {
                                        setConfirmCancelId(null);
                                        setCancelReason('');
                                      }}
                                    >
                                      Voltar
                                    </Button>
                                  </div>
                                </div>
                              ) : (
                                <div className="inline-flex flex-wrap justify-end gap-1.5">
                                  {canConfirm && (
                                    <Button
                                      size="sm"
                                      variant="secondary"
                                      disabled={busySubId === sub.id}
                                      onClick={() => handleConfirmPayment(sub)}
                                    >
                                      Confirmar pagamento
                                    </Button>
                                  )}
                                  {canMarkPastDue && (
                                    <Button
                                      size="sm"
                                      variant="secondary"
                                      disabled={busySubId === sub.id}
                                      onClick={() => handleMarkPastDue(sub)}
                                    >
                                      Marcar inadimplente
                                    </Button>
                                  )}
                                  <Button
                                    size="sm"
                                    variant="ghost"
                                    disabled={busySubId === sub.id}
                                    onClick={() => {
                                      setConfirmCancelId(sub.id);
                                      setCancelReason('');
                                    }}
                                  >
                                    Cancelar
                                  </Button>
                                </div>
                              )
                            ) : (
                              <span className="text-xs text-ink-subtle">Encerrada</span>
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
                  Página {pageData.page + 1} de {Math.max(pageData.totalPages, 1)} (
                  {pageData.totalElements} assinaturas)
                </span>
                <div className="flex gap-2">
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={pageData.page <= 0}
                    onClick={() => setPageIndex((prev) => Math.max(prev - 1, 0))}
                  >
                    Anterior
                  </Button>
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={pageData.page + 1 >= pageData.totalPages}
                    onClick={() => setPageIndex((prev) => prev + 1)}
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
          id="billing-panel-reports"
          role="tabpanel"
          aria-labelledby="billing-tab-reports"
          className="space-y-6"
        >
          {reportLoading ? (
            <LoadingState message="Calculando indicadores comerciais..." />
          ) : reportError ? (
            <ErrorState
              message={reportError}
              onRetry={() => setReportReloadKey((prev) => prev + 1)}
              retryAriaLabel="Tentar carregar relatório comercial novamente"
            />
          ) : report ? (
            <>
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
                  <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                    MRR ativo
                  </p>
                  <p className="mt-2 text-2xl font-bold text-ink">
                    {formatPriceBrl(report.mrrBrl)}
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">
                    {report.activeSubscriptions} ativa(s) · {report.pendingPaymentSubscriptions}{' '}
                    pendente(s) · {report.totalSubscriptions} total
                  </p>
                </div>

                <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
                  <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                    Valor em atraso
                  </p>
                  <p className="mt-2 text-2xl font-bold text-danger-text">
                    {formatPriceBrl(report.pastDueAmountBrl)}
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">
                    {report.pastDueSubscriptions} inadimplente(s)
                  </p>
                </div>

                <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
                  <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                    Inadimplência
                  </p>
                  <p className="mt-2 text-2xl font-bold text-ink">
                    {report.delinquencyRatePercent.toFixed(2).replace('.', ',')}%
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">
                    sobre ativas + atrasadas
                  </p>
                </div>

                <div className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm">
                  <p className="text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                    Churn total
                  </p>
                  <p className="mt-2 text-2xl font-bold text-ink">
                    {report.churnRatePercent.toFixed(2).replace('.', ',')}%
                  </p>
                  <p className="mt-1 text-xs text-ink-muted">
                    {report.cancelledSubscriptions} canc. · {report.expiredSubscriptions} exp.
                  </p>
                </div>
              </div>

              <section className="space-y-3 rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6">
                <h2 className="text-lg font-semibold text-ink">Receita por plano</h2>
                {report.byPlan.length === 0 ? (
                  <EmptyState
                    variant="compact"
                    headingLevel="h3"
                    title="Sem dados comerciais ainda"
                    description="Crie ou ative assinaturas para acompanhar a quebra por plano."
                  />
                ) : (
                  <div className="overflow-x-auto">
                    <table className="w-full min-w-[32rem] border-collapse text-left text-sm">
                      <thead>
                        <tr className="border-b border-border-default text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                          <th scope="col" className="py-2 pr-4">Plano</th>
                          <th scope="col" className="py-2 pr-4">Ativas</th>
                          <th scope="col" className="py-2 pr-4">Em atraso</th>
                          <th scope="col" className="py-2 text-right">MRR</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border-default">
                        {report.byPlan.map((row) => (
                          <tr key={row.planId}>
                            <td className="py-2.5 pr-4 font-medium text-ink">
                              {row.planName}{' '}
                              <span className="text-xs text-ink-subtle">({row.planCode})</span>
                            </td>
                            <td className="py-2.5 pr-4 text-ink-muted">{row.activeCount}</td>
                            <td className="py-2.5 pr-4 text-ink-muted">{row.pastDueCount}</td>
                            <td className="py-2.5 text-right font-semibold text-ink">
                              {formatPriceBrl(row.mrrBrl)}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
                <p className="text-xs text-ink-subtle">
                  Atualizado em {formatAdminDateTime(report.generatedAt)}.
                </p>
              </section>
            </>
          ) : null}
        </div>
      )}
    </section>
  );
}
