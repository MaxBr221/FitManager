import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  assignAcademyPlan,
  createAcademy,
  deactivateAcademy,
  deactivateAcademyProfessional,
  getAcademyOverview,
  getAcademyPlanUsage,
  linkAcademyProfessional,
  listAcademies,
  listAcademyAuditEvents,
  listAcademyProfessionals,
  listPlans,
  reactivateAcademy,
  reactivateAcademyProfessional,
  reissueProfessionalInvite,
  updateAcademy,
  updateAcademyProfessional,
} from '../admin/api.ts';
import {
  AUDIT_ACTION_LABELS,
  AUDIT_ORIGIN_LABELS,
  AUDIT_TARGET_LABELS,
  formatAdminDateTime,
  formatPlanLimit,
  USER_STATUS_META,
} from '../admin/format.ts';
import type {
  AcademyOverviewResponse,
  AcademyPlanUsageResponse,
  AcademyResponse,
  AdministrativeAuditEventPageResponse,
  PlanResponse,
  ProfessionalResponse,
  SaveAcademyPayload,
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
import {
  buildDescribedBy,
  extractFieldErrors,
  isValidEmail,
} from '../components/ui/formValidation.ts';
import { LoadingState } from '../components/ui/LoadingState.tsx';

type ActiveFilter = 'all' | 'active' | 'inactive';
type AcademyDetailTab = 'overview' | 'professionals' | 'audit';

interface AcademyFormState {
  name: string;
  email: string;
  phone: string;
  address: string;
}

interface IssuedInviteNotice {
  professionalName: string;
  token: string;
  expiresAt: string;
}

const EMPTY_ACADEMY_FORM: AcademyFormState = {
  name: '',
  email: '',
  phone: '',
  address: '',
};

const ACADEMY_FORM_FIELDS = ['name', 'email', 'phone', 'address'] as const;
const PROFESSIONAL_LINK_FIELDS = ['name', 'email'] as const;

export function AdminAcademiesPage() {
  const { accessToken, clearSession } = useAuth();

  const [filter, setFilter] = useState<ActiveFilter>('all');
  const [academies, setAcademies] = useState<AcademyResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [listError, setListError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingAcademy, setEditingAcademy] = useState<AcademyResponse | null>(null);
  const [academyForm, setAcademyForm] = useState<AcademyFormState>(EMPTY_ACADEMY_FORM);
  const [academyFieldErrors, setAcademyFieldErrors] = useState<Record<string, string>>({});
  const [academyFormError, setAcademyFormError] = useState<string | null>(null);
  const [isSavingAcademy, setIsSavingAcademy] = useState(false);

  const [confirmToggleAcademyId, setConfirmToggleAcademyId] = useState<string | null>(null);
  const [busyAcademyId, setBusyAcademyId] = useState<string | null>(null);
  const [pageFeedback, setPageFeedback] = useState<{
    variant: 'success' | 'error';
    message: string;
  } | null>(null);

  const [selectedAcademy, setSelectedAcademy] = useState<AcademyResponse | null>(null);
  const [detailTab, setDetailTab] = useState<AcademyDetailTab>('overview');
  const [overview, setOverview] = useState<AcademyOverviewResponse | null>(null);
  const [planUsage, setPlanUsage] = useState<AcademyPlanUsageResponse | null>(null);
  const [planUsageError, setPlanUsageError] = useState<string | null>(null);
  const [availablePlans, setAvailablePlans] = useState<PlanResponse[]>([]);
  const [selectedPlanId, setSelectedPlanId] = useState<string>('');
  const [isAssigningPlan, setIsAssigningPlan] = useState(false);
  const [professionals, setProfessionals] = useState<ProfessionalResponse[]>([]);
  const [auditPage, setAuditPage] = useState<AdministrativeAuditEventPageResponse | null>(null);
  const [auditPageIndex, setAuditPageIndex] = useState(0);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState<string | null>(null);
  const [detailReloadKey, setDetailReloadKey] = useState(0);

  const [proName, setProName] = useState('');
  const [proEmail, setProEmail] = useState('');
  const [proFieldErrors, setProFieldErrors] = useState<Record<string, string>>({});
  const [proFormError, setProFormError] = useState<string | null>(null);
  const [isLinkingPro, setIsLinkingPro] = useState(false);

  const [editingProId, setEditingProId] = useState<string | null>(null);
  const [editingProName, setEditingProName] = useState('');
  const [editingProError, setEditingProError] = useState<string | null>(null);
  const [busyProId, setBusyProId] = useState<string | null>(null);
  const [confirmToggleProId, setConfirmToggleProId] = useState<string | null>(null);
  const [issuedInvite, setIssuedInvite] = useState<IssuedInviteNotice | null>(null);
  const [copiedInvite, setCopiedInvite] = useState(false);

  const selectedAcademyId = selectedAcademy?.id ?? null;

  const activeFilterValue =
    filter === 'all' ? null : filter === 'active';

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

    listAcademies({ accessToken, signal: controller.signal }, activeFilterValue)
      .then((items) => {
        if (!controller.signal.aborted) {
          setAcademies(items);
          setSelectedAcademy((prev) =>
            prev ? items.find((item) => item.id === prev.id) ?? prev : null,
          );
        }
      })
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar as academias.',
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

  useEffect(() => {
    if (!accessToken || !selectedAcademyId) {
      return;
    }

    const controller = new AbortController();
    setDetailLoading(true);
    setDetailError(null);

    const request =
      detailTab === 'overview'
        ? Promise.all([
            getAcademyOverview(
              { accessToken, signal: controller.signal },
              selectedAcademyId,
            ),
            getAcademyPlanUsage(
              { accessToken, signal: controller.signal },
              selectedAcademyId,
            )
              .then((usage) => ({ ok: true as const, usage }))
              .catch((error: unknown) => {
                if (
                  isAbortError(error) ||
                  (error instanceof ApiError && error.status === 401)
                ) {
                  throw error;
                }
                return {
                  ok: false as const,
                  message:
                    error instanceof ApiError
                      ? error.message
                      : 'Não foi possível carregar o uso do plano.',
                };
              }),
            listPlans({ accessToken, signal: controller.signal }, true).catch(
              (error: unknown) => {
                if (
                  isAbortError(error) ||
                  (error instanceof ApiError && error.status === 401)
                ) {
                  throw error;
                }
                return [] as PlanResponse[];
              },
            ),
          ]).then(([overviewData, usageResult, plansData]) => {
            if (!controller.signal.aborted) {
              setOverview(overviewData);
              if (usageResult.ok) {
                setPlanUsage(usageResult.usage);
                setPlanUsageError(null);
                setSelectedPlanId(usageResult.usage.plan?.id ?? '');
              } else {
                setPlanUsage(null);
                setPlanUsageError(usageResult.message);
              }
              setAvailablePlans(plansData);
            }
          })
        : detailTab === 'professionals'
          ? listAcademyProfessionals(
              { accessToken, signal: controller.signal },
              selectedAcademyId,
            ).then((data) => {
              if (!controller.signal.aborted) {
                setProfessionals(data);
              }
            })
          : listAcademyAuditEvents(
              { accessToken, signal: controller.signal },
              selectedAcademyId,
              auditPageIndex,
              10,
            ).then((data) => {
              if (!controller.signal.aborted) {
                setAuditPage(data);
              }
            });

    request
      .catch((error: unknown) => {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível carregar os detalhes da academia.',
        );
        if (message && !controller.signal.aborted) {
          setDetailError(message);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setDetailLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [
    accessToken,
    auditPageIndex,
    detailReloadKey,
    detailTab,
    handleUnauthorizedOrError,
    selectedAcademyId,
  ]);

  function openCreateForm() {
    setEditingAcademy(null);
    setAcademyForm(EMPTY_ACADEMY_FORM);
    setAcademyFieldErrors({});
    setAcademyFormError(null);
    setIsFormOpen(true);
  }

  function openEditForm(academy: AcademyResponse) {
    setEditingAcademy(academy);
    setAcademyForm({
      name: academy.name,
      email: academy.email ?? '',
      phone: academy.phone ?? '',
      address: academy.address ?? '',
    });
    setAcademyFieldErrors({});
    setAcademyFormError(null);
    setIsFormOpen(true);
  }

  function closeAcademyForm() {
    setIsFormOpen(false);
    setEditingAcademy(null);
    setAcademyFieldErrors({});
    setAcademyFormError(null);
  }

  function openAcademyDetails(academy: AcademyResponse) {
    if (selectedAcademy?.id !== academy.id) {
      setOverview(null);
      setPlanUsage(null);
      setSelectedPlanId(academy.planId ?? '');
      setProfessionals([]);
      setAuditPage(null);
      setAuditPageIndex(0);
      setDetailTab('overview');
      setIssuedInvite(null);
      setCopiedInvite(false);
      setProName('');
      setProEmail('');
      setProFieldErrors({});
      setProFormError(null);
      setEditingProId(null);
      setConfirmToggleProId(null);
    }
    setSelectedAcademy(academy);
  }

  async function handleAcademySubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || isSavingAcademy) {
      return;
    }

    const errors: Record<string, string> = {};
    const name = academyForm.name.trim();
    const email = academyForm.email.trim();
    const phone = academyForm.phone.trim();
    const address = academyForm.address.trim();

    if (!name) {
      errors.name = 'Nome da academia é obrigatório.';
    } else if (name.length > 120) {
      errors.name = 'Nome da academia deve ter no máximo 120 caracteres.';
    }
    if (email && !isValidEmail(email)) {
      errors.email = 'Informe um e-mail válido.';
    }
    if (phone.length > 30) {
      errors.phone = 'Telefone deve ter no máximo 30 caracteres.';
    }
    if (address.length > 255) {
      errors.address = 'Endereço deve ter no máximo 255 caracteres.';
    }

    if (Object.keys(errors).length > 0) {
      setAcademyFieldErrors(errors);
      setAcademyFormError(null);
      return;
    }

    const payload: SaveAcademyPayload = {
      name,
      email: email || null,
      phone: phone || null,
      address: address || null,
    };

    setIsSavingAcademy(true);
    setAcademyFieldErrors({});
    setAcademyFormError(null);
    setPageFeedback(null);

    try {
      const saved = editingAcademy
        ? await updateAcademy({ accessToken }, editingAcademy.id, payload)
        : await createAcademy({ accessToken }, payload);

      closeAcademyForm();
      setPageFeedback({
        variant: 'success',
        message: editingAcademy
          ? `Academia "${saved.name}" atualizada com sucesso.`
          : `Academia "${saved.name}" cadastrada com sucesso.`,
      });
      setReloadKey((prev) => prev + 1);
      if (selectedAcademy?.id === saved.id) {
        setSelectedAcademy(saved);
        setDetailReloadKey((prev) => prev + 1);
      }
    } catch (error) {
      const mapped = extractFieldErrors(error);
      if (Object.keys(mapped).length > 0) {
        const known: Record<string, string> = {};
        const unknown: string[] = [];
        for (const [key, val] of Object.entries(mapped)) {
          if ((ACADEMY_FORM_FIELDS as readonly string[]).includes(key)) {
            known[key] = val;
          } else {
            unknown.push(val);
          }
        }
        setAcademyFieldErrors(known);
        setAcademyFormError(unknown.length > 0 ? unknown.join(' ') : null);
      } else {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível salvar a academia.',
        );
        if (message) {
          setAcademyFormError(message);
        }
      }
    } finally {
      setIsSavingAcademy(false);
    }
  }

  async function handleToggleAcademyActive(academy: AcademyResponse) {
    if (!accessToken || busyAcademyId) {
      return;
    }
    setBusyAcademyId(academy.id);
    setConfirmToggleAcademyId(null);
    setPageFeedback(null);

    try {
      const updated = academy.active
        ? await deactivateAcademy({ accessToken }, academy.id)
        : await reactivateAcademy({ accessToken }, academy.id);
      setPageFeedback({
        variant: 'success',
        message: updated.active
          ? `Academia "${updated.name}" reativada.`
          : `Academia "${updated.name}" desativada preservando vínculos e histórico.`,
      });
      setReloadKey((prev) => prev + 1);
      if (selectedAcademy?.id === updated.id) {
        setSelectedAcademy(updated);
        setDetailReloadKey((prev) => prev + 1);
      }
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível alterar o status da academia.',
      );
      if (message) {
        setPageFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyAcademyId(null);
    }
  }

  async function handleLinkProfessional(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!accessToken || !selectedAcademy || isLinkingPro) {
      return;
    }

    const name = proName.trim();
    const email = proEmail.trim();
    const errors: Record<string, string> = {};

    if (!name) {
      errors.name = 'Nome do profissional é obrigatório.';
    } else if (name.length > 120) {
      errors.name = 'Nome deve ter no máximo 120 caracteres.';
    }
    if (!email) {
      errors.email = 'E-mail do profissional é obrigatório.';
    } else if (!isValidEmail(email)) {
      errors.email = 'Informe um e-mail válido.';
    }

    if (Object.keys(errors).length > 0) {
      setProFieldErrors(errors);
      setProFormError(null);
      return;
    }

    setIsLinkingPro(true);
    setProFieldErrors({});
    setProFormError(null);
    setIssuedInvite(null);
    setCopiedInvite(false);
    setPageFeedback(null);

    try {
      const result = await linkAcademyProfessional(
        { accessToken },
        selectedAcademy.id,
        { name, email },
      );
      setProName('');
      setProEmail('');
      if (result.activationRequired && result.activationToken && result.expiresAt) {
        setIssuedInvite({
          professionalName: name,
          token: result.activationToken,
          expiresAt: result.expiresAt,
        });
      } else {
        setPageFeedback({
          variant: 'success',
          message: `Profissional "${name}" vinculado com sucesso (conta já ativa).`,
        });
      }
      setDetailReloadKey((prev) => prev + 1);
    } catch (error) {
      const mapped = extractFieldErrors(error);
      if (Object.keys(mapped).length > 0) {
        const known: Record<string, string> = {};
        const unknown: string[] = [];
        for (const [key, val] of Object.entries(mapped)) {
          if ((PROFESSIONAL_LINK_FIELDS as readonly string[]).includes(key)) {
            known[key] = val;
          } else {
            unknown.push(val);
          }
        }
        setProFieldErrors(known);
        setProFormError(unknown.length > 0 ? unknown.join(' ') : null);
      } else {
        const message = handleUnauthorizedOrError(
          error,
          'Não foi possível vincular o profissional.',
        );
        if (message) {
          setProFormError(message);
        }
      }
    } finally {
      setIsLinkingPro(false);
    }
  }

  async function handleSaveProName(pro: ProfessionalResponse) {
    if (!accessToken || !selectedAcademy || busyProId) {
      return;
    }
    const trimmed = editingProName.trim();
    if (!trimmed) {
      setEditingProError('Nome do profissional é obrigatório.');
      return;
    }

    setBusyProId(pro.membershipId);
    setEditingProError(null);
    setPageFeedback(null);
    try {
      await updateAcademyProfessional(
        { accessToken },
        selectedAcademy.id,
        pro.membershipId,
        { name: trimmed },
      );
      setEditingProId(null);
      setPageFeedback({
        variant: 'success',
        message: 'Dados do profissional atualizados.',
      });
      setDetailReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível atualizar o profissional.',
      );
      if (message) {
        setPageFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyProId(null);
    }
  }

  async function handleReissueInvite(pro: ProfessionalResponse) {
    if (!accessToken || !selectedAcademy || busyProId) {
      return;
    }
    setBusyProId(pro.membershipId);
    setIssuedInvite(null);
    setCopiedInvite(false);
    setPageFeedback(null);
    try {
      const result = await reissueProfessionalInvite(
        { accessToken },
        selectedAcademy.id,
        pro.membershipId,
      );
      setIssuedInvite({
        professionalName: pro.name,
        token: result.activationToken,
        expiresAt: result.expiresAt,
      });
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível reemitir o convite.',
      );
      if (message) {
        setPageFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyProId(null);
    }
  }

  async function handleToggleProActive(pro: ProfessionalResponse) {
    if (!accessToken || !selectedAcademy || busyProId) {
      return;
    }
    setBusyProId(pro.membershipId);
    setConfirmToggleProId(null);
    setPageFeedback(null);
    try {
      const updated = pro.active
        ? await deactivateAcademyProfessional(
            { accessToken },
            selectedAcademy.id,
            pro.membershipId,
          )
        : await reactivateAcademyProfessional(
            { accessToken },
            selectedAcademy.id,
            pro.membershipId,
          );
      setPageFeedback({
        variant: 'success',
        message: updated.active
          ? `Vínculo de "${updated.name}" reativado.`
          : `Vínculo de "${updated.name}" desativado preservando histórico.`,
      });
      setDetailReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível alterar o vínculo do profissional.',
      );
      if (message) {
        setPageFeedback({ variant: 'error', message });
      }
    } finally {
      setBusyProId(null);
    }
  }

  async function handleAssignPlan() {
    if (!accessToken || !selectedAcademyId || isAssigningPlan) {
      return;
    }
    setIsAssigningPlan(true);
    setPageFeedback(null);
    try {
      const updated = await assignAcademyPlan(
        { accessToken },
        selectedAcademyId,
        selectedPlanId || null,
      );
      setSelectedAcademy(updated);
      setPageFeedback({
        variant: 'success',
        message: selectedPlanId
          ? `Plano da academia "${updated.name}" atualizado com sucesso.`
          : `Plano removido de "${updated.name}" (modo ilimitado).`,
      });
      setDetailReloadKey((prev) => prev + 1);
      setReloadKey((prev) => prev + 1);
    } catch (error) {
      const message = handleUnauthorizedOrError(
        error,
        'Não foi possível atualizar o plano da academia.',
      );
      if (message) {
        setPageFeedback({ variant: 'error', message });
      }
    } finally {
      setIsAssigningPlan(false);
    }
  }

  async function handleCopyInvite() {
    if (!issuedInvite || !navigator.clipboard) {
      return;
    }
    try {
      await navigator.clipboard.writeText(issuedInvite.token);
      setCopiedInvite(true);
    } catch {
      setCopiedInvite(false);
    }
  }

  return (
    <section className="mx-auto max-w-6xl space-y-6">
      <Breadcrumbs
        items={[
          { label: 'Visão geral', to: ROUTES.admin },
          { label: 'Academias' },
        ]}
      />

      <header className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">
            Academias
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Cadastro global, status operacional, contadores agregados e vínculo de profissionais.
          </p>
        </div>
        <Button onClick={openCreateForm}>Nova academia</Button>
      </header>

      {pageFeedback && (
        <FormAlert variant={pageFeedback.variant}>
          {pageFeedback.message}
        </FormAlert>
      )}

      {isFormOpen && (
        <section
          aria-labelledby="academy-form-heading"
          className="rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
        >
          <div className="mb-4 flex items-center justify-between gap-2">
            <h2 id="academy-form-heading" className="text-lg font-semibold text-ink">
              {editingAcademy ? 'Editar academia' : 'Cadastrar nova academia'}
            </h2>
            <Button variant="ghost" size="sm" onClick={closeAcademyForm}>
              Cancelar
            </Button>
          </div>

          <form onSubmit={handleAcademySubmit} noValidate className="space-y-4">
            {academyFormError && (
              <FormAlert variant="error">{academyFormError}</FormAlert>
            )}

            <div className="grid gap-4 sm:grid-cols-2">
              <FormField
                id="academy-name"
                label="Nome da academia"
                required
                error={academyFieldErrors.name}
              >
                <input
                  id="academy-name"
                  type="text"
                  maxLength={120}
                  value={academyForm.name}
                  onChange={(e) => {
                    setAcademyForm((prev) => ({ ...prev, name: e.target.value }));
                    setAcademyFieldErrors((prev) => ({ ...prev, name: '' }));
                  }}
                  aria-required="true"
                  aria-invalid={Boolean(academyFieldErrors.name)}
                  aria-describedby={buildDescribedBy(
                    academyFieldErrors.name && 'academy-name-error',
                  )}
                  className={inputClasses(Boolean(academyFieldErrors.name))}
                />
              </FormField>

              <FormField
                id="academy-email"
                label="E-mail de contato"
                error={academyFieldErrors.email}
              >
                <input
                  id="academy-email"
                  type="email"
                  maxLength={254}
                  value={academyForm.email}
                  onChange={(e) => {
                    setAcademyForm((prev) => ({ ...prev, email: e.target.value }));
                    setAcademyFieldErrors((prev) => ({ ...prev, email: '' }));
                  }}
                  aria-invalid={Boolean(academyFieldErrors.email)}
                  aria-describedby={buildDescribedBy(
                    academyFieldErrors.email && 'academy-email-error',
                  )}
                  className={inputClasses(Boolean(academyFieldErrors.email))}
                />
              </FormField>

              <FormField
                id="academy-phone"
                label="Telefone"
                error={academyFieldErrors.phone}
              >
                <input
                  id="academy-phone"
                  type="tel"
                  maxLength={30}
                  value={academyForm.phone}
                  onChange={(e) => {
                    setAcademyForm((prev) => ({ ...prev, phone: e.target.value }));
                    setAcademyFieldErrors((prev) => ({ ...prev, phone: '' }));
                  }}
                  aria-invalid={Boolean(academyFieldErrors.phone)}
                  aria-describedby={buildDescribedBy(
                    academyFieldErrors.phone && 'academy-phone-error',
                  )}
                  className={inputClasses(Boolean(academyFieldErrors.phone))}
                />
              </FormField>

              <FormField
                id="academy-address"
                label="Endereço"
                error={academyFieldErrors.address}
              >
                <input
                  id="academy-address"
                  type="text"
                  maxLength={255}
                  value={academyForm.address}
                  onChange={(e) => {
                    setAcademyForm((prev) => ({ ...prev, address: e.target.value }));
                    setAcademyFieldErrors((prev) => ({ ...prev, address: '' }));
                  }}
                  aria-invalid={Boolean(academyFieldErrors.address)}
                  aria-describedby={buildDescribedBy(
                    academyFieldErrors.address && 'academy-address-error',
                  )}
                  className={inputClasses(Boolean(academyFieldErrors.address))}
                />
              </FormField>
            </div>

            <div className="flex flex-wrap justify-end gap-2">
              <Button variant="secondary" onClick={closeAcademyForm}>
                Fechar
              </Button>
              <Button type="submit" disabled={isSavingAcademy}>
                {isSavingAcademy
                  ? 'Salvando...'
                  : editingAcademy
                    ? 'Salvar alterações'
                    : 'Cadastrar academia'}
              </Button>
            </div>
          </form>
        </section>
      )}

      <div className="flex flex-wrap gap-2" role="group" aria-label="Filtrar academias por status">
        {(
          [
            { key: 'all', label: 'Todas' },
            { key: 'active', label: 'Ativas' },
            { key: 'inactive', label: 'Inativas' },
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

      {isLoading ? (
        <LoadingState message="Carregando academias..." />
      ) : listError ? (
        <ErrorState
          message={listError}
          onRetry={() => setReloadKey((prev) => prev + 1)}
          retryAriaLabel="Tentar carregar academias novamente"
        />
      ) : academies.length === 0 ? (
        <EmptyState
          title="Nenhuma academia encontrada"
          description="Cadastre a primeira academia ou ajuste o filtro de status."
          action={<Button onClick={openCreateForm}>Nova academia</Button>}
        />
      ) : (
        <ul className="space-y-3">
          {academies.map((academy) => {
            const isSelected = selectedAcademy?.id === academy.id;
            return (
              <li
                key={academy.id}
                className={`rounded-2xl border bg-surface p-5 shadow-sm transition ${
                  isSelected ? 'border-brand ring-1 ring-brand' : 'border-border-default'
                }`}
              >
                <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="break-words text-base font-semibold text-ink">
                        {academy.name}
                      </h2>
                      <Badge variant={academy.active ? 'success' : 'danger'}>
                        {academy.active ? 'Ativa' : 'Inativa'}
                      </Badge>
                    </div>
                    <p className="break-words text-sm text-ink-muted">
                      {[academy.email, academy.phone].filter(Boolean).join(' · ') ||
                        'Sem contato informado'}
                    </p>
                    {academy.address && (
                      <p className="break-words text-xs text-ink-subtle">{academy.address}</p>
                    )}
                    <p className="font-mono text-xs text-ink-subtle">ID: {academy.id}</p>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <Button
                      size="sm"
                      variant={isSelected ? 'primary' : 'secondary'}
                      onClick={() => openAcademyDetails(academy)}
                    >
                      Gerenciar
                    </Button>
                    <Button
                      size="sm"
                      variant="secondary"
                      onClick={() => openEditForm(academy)}
                    >
                      Editar
                    </Button>
                    {confirmToggleAcademyId === academy.id ? (
                      <>
                        <Button
                          size="sm"
                          variant={academy.active ? 'danger' : 'primary'}
                          disabled={busyAcademyId === academy.id}
                          onClick={() => handleToggleAcademyActive(academy)}
                        >
                          {academy.active ? 'Confirmar desativação' : 'Confirmar reativação'}
                        </Button>
                        <Button
                          size="sm"
                          variant="ghost"
                          onClick={() => setConfirmToggleAcademyId(null)}
                        >
                          Cancelar
                        </Button>
                      </>
                    ) : (
                      <Button
                        size="sm"
                        variant={academy.active ? 'ghost' : 'secondary'}
                        disabled={busyAcademyId === academy.id}
                        onClick={() => setConfirmToggleAcademyId(academy.id)}
                      >
                        {academy.active ? 'Desativar' : 'Reativar'}
                      </Button>
                    )}
                  </div>
                </div>
              </li>
            );
          })}
        </ul>
      )}

      {selectedAcademy && (
        <section
          aria-labelledby="academy-detail-heading"
          className="space-y-5 rounded-2xl border border-border-default bg-surface p-5 shadow-sm sm:p-6"
        >
          <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
            <div className="min-w-0">
              <h2
                id="academy-detail-heading"
                className="break-words text-xl font-bold text-ink"
              >
                {selectedAcademy.name}
              </h2>
              <p className="mt-1 text-xs text-ink-subtle">
                Governança global: apenas contadores agregados, vínculos profissionais e trilha sem PII.
              </p>
            </div>
            <Button
              variant="ghost"
              size="sm"
              onClick={() => {
                setSelectedAcademy(null);
                setIssuedInvite(null);
              }}
            >
              Fechar painel
            </Button>
          </div>

          <div
            role="tablist"
            aria-label="Seções da academia selecionada"
            className="flex flex-wrap gap-2 border-b border-border-default pb-3"
          >
            {(
              [
                { key: 'overview', label: 'Visão consolidada' },
                { key: 'professionals', label: 'Profissionais' },
                { key: 'audit', label: 'Auditoria' },
              ] as const
            ).map((tab) => (
              <Button
                key={tab.key}
                id={`academy-tab-${tab.key}`}
                role="tab"
                aria-selected={detailTab === tab.key}
                aria-controls={`academy-panel-${tab.key}`}
                variant={detailTab === tab.key ? 'primary' : 'secondary'}
                size="sm"
                onClick={() => {
                  setDetailTab(tab.key);
                  setIssuedInvite(null);
                }}
              >
                {tab.label}
              </Button>
            ))}
          </div>

          <div
            id={`academy-panel-${detailTab}`}
            role="tabpanel"
            aria-labelledby={`academy-tab-${detailTab}`}
          >

          {detailLoading ? (
            <LoadingState variant="compact" message="Carregando dados da academia..." />
          ) : detailError ? (
            <ErrorState
              variant="compact"
              message={detailError}
              onRetry={() => setDetailReloadKey((prev) => prev + 1)}
              retryAriaLabel="Tentar carregar detalhes da academia novamente"
            />
          ) : detailTab === 'overview' && overview ? (
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="rounded-xl border border-border-default bg-canvas p-4">
                <h3 className="text-sm font-semibold text-ink">Profissionais</h3>
                <dl className="mt-3 grid grid-cols-2 gap-3 text-sm">
                  <div>
                    <dt className="text-xs text-ink-subtle">Total</dt>
                    <dd className="text-xl font-bold text-ink">{overview.professionals.total}</dd>
                  </div>
                  <div>
                    <dt className="text-xs text-ink-subtle">Ativos</dt>
                    <dd className="text-xl font-bold text-success-text">
                      {overview.professionals.active}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-ink-subtle">Inativos</dt>
                    <dd className="text-xl font-bold text-ink-muted">
                      {overview.professionals.inactive}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-ink-subtle">Pendentes</dt>
                    <dd className="text-xl font-bold text-warning-text">
                      {overview.professionals.pendingActivation}
                    </dd>
                  </div>
                </dl>
              </div>

              <div className="rounded-xl border border-border-default bg-canvas p-4">
                <h3 className="text-sm font-semibold text-ink">Alunos (agregado)</h3>
                <dl className="mt-3 grid grid-cols-2 gap-3 text-sm">
                  <div>
                    <dt className="text-xs text-ink-subtle">Total</dt>
                    <dd className="text-xl font-bold text-ink">{overview.students.total}</dd>
                  </div>
                  <div>
                    <dt className="text-xs text-ink-subtle">Ativos</dt>
                    <dd className="text-xl font-bold text-success-text">
                      {overview.students.active}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-ink-subtle">Inativos</dt>
                    <dd className="text-xl font-bold text-ink-muted">
                      {overview.students.inactive}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-ink-subtle">Pendentes</dt>
                    <dd className="text-xl font-bold text-warning-text">
                      {overview.students.pendingActivation}
                    </dd>
                  </div>
                </dl>
              </div>
              <div className="rounded-xl border border-border-default bg-canvas p-4 sm:col-span-2">
                {planUsageError ? (
                  <ErrorState
                    variant="compact"
                    message={planUsageError}
                    onRetry={() => setDetailReloadKey((prev) => prev + 1)}
                    retryAriaLabel="Tentar carregar uso do plano novamente"
                  />
                ) : (
                  <>
                <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
                  <div>
                    <h3 className="text-sm font-semibold text-ink">Plano e limites</h3>
                    <p className="mt-0.5 text-xs text-ink-muted">
                      {planUsage?.plan
                        ? `Plano atual: ${planUsage.plan.name} (${planUsage.plan.code})${planUsage.plan.active ? '' : ' — inativo'}`
                        : 'Sem plano atribuído (limites desabilitados).'}
                    </p>
                  </div>
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-end">
                    <div>
                      <label
                        htmlFor="academy-plan-select"
                        className="block text-xs font-semibold text-ink"
                      >
                        Alterar plano
                      </label>
                      <select
                        id="academy-plan-select"
                        value={selectedPlanId}
                        onChange={(e) => setSelectedPlanId(e.target.value)}
                        className={inputClasses(false, 'mt-1 min-w-48')}
                      >
                        <option value="">Sem plano (ilimitado)</option>
                        {planUsage?.plan &&
                          !planUsage.plan.active && (
                            <option value={planUsage.plan.id} disabled>
                              {planUsage.plan.name} ({planUsage.plan.code} — inativo)
                            </option>
                          )}
                        {availablePlans.map((plan) => (
                          <option key={plan.id} value={plan.id}>
                            {plan.name} ({plan.code})
                          </option>
                        ))}
                      </select>
                    </div>
                    <Button
                      size="sm"
                      disabled={
                        isAssigningPlan ||
                        Boolean(
                          planUsage?.plan &&
                            !planUsage.plan.active &&
                            selectedPlanId === planUsage.plan.id,
                        )
                      }
                      onClick={handleAssignPlan}
                    >
                      {isAssigningPlan ? 'Aplicando...' : 'Aplicar plano'}
                    </Button>
                  </div>
                </div>
                {planUsage && (
                  <dl className="mt-4 grid gap-3 text-sm sm:grid-cols-3">
                    <div className="rounded-lg border border-border-default bg-surface p-3">
                      <dt className="text-xs text-ink-subtle">Alunos ativos</dt>
                      <dd className="mt-1 text-lg font-bold text-ink">
                        {planUsage.activeStudents}{' '}
                        <span className="text-xs font-medium text-ink-subtle">
                          / {formatPlanLimit(planUsage.plan?.maxActiveStudents ?? null)}
                        </span>
                      </dd>
                    </div>
                    <div className="rounded-lg border border-border-default bg-surface p-3">
                      <dt className="text-xs text-ink-subtle">Profissionais ativos</dt>
                      <dd className="mt-1 text-lg font-bold text-ink">
                        {planUsage.activeProfessionals}{' '}
                        <span className="text-xs font-medium text-ink-subtle">
                          / {formatPlanLimit(planUsage.plan?.maxActiveProfessionals ?? null)}
                        </span>
                      </dd>
                    </div>
                    <div className="rounded-lg border border-border-default bg-surface p-3">
                      <dt className="text-xs text-ink-subtle">Exercícios personalizados</dt>
                      <dd className="mt-1 text-lg font-bold text-ink">
                        {planUsage.activeCustomExercises}{' '}
                        <span className="text-xs font-medium text-ink-subtle">
                          / {formatPlanLimit(planUsage.plan?.maxCustomExercises ?? null)}
                        </span>
                      </dd>
                    </div>
                  </dl>
                )}
                  </>
                )}
              </div>

              <p className="text-xs text-ink-subtle sm:col-span-2">
                Atualizado em {formatAdminDateTime(overview.generatedAt)}.
              </p>
            </div>
          ) : detailTab === 'professionals' ? (
            <div className="space-y-5">
              {issuedInvite && (
                <div className="space-y-2 rounded-lg border border-border-default bg-surface-subtle p-3 text-sm">
                  <div role="status" aria-live="polite" className="space-y-1">
                    <p className="font-semibold text-ink">
                      Convite de ativação emitido para {issuedInvite.professionalName}
                    </p>
                    <p className="text-xs text-ink-muted">
                      Copie agora: este token não será exibido novamente. Válido até{' '}
                      {formatAdminDateTime(issuedInvite.expiresAt)}.
                    </p>
                  </div>
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
                    <code className="block min-w-0 flex-1 overflow-x-auto rounded border border-border-default bg-surface px-2.5 py-1.5 font-mono text-xs text-ink">
                      {issuedInvite.token}
                    </code>
                    <Button size="sm" variant="secondary" onClick={handleCopyInvite}>
                      {copiedInvite ? 'Copiado!' : 'Copiar token'}
                    </Button>
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={() => {
                        setIssuedInvite(null);
                        setCopiedInvite(false);
                      }}
                    >
                      Ocultar
                    </Button>
                  </div>
                </div>
              )}

              <form
                onSubmit={handleLinkProfessional}
                noValidate
                className="space-y-4 rounded-xl border border-border-default bg-canvas p-4"
              >
                <h3 className="text-sm font-semibold text-ink">Vincular profissional</h3>
                {proFormError && <FormAlert variant="error">{proFormError}</FormAlert>}
                <div className="grid gap-4 sm:grid-cols-2">
                  <FormField
                    id="pro-name"
                    label="Nome"
                    required
                    error={proFieldErrors.name}
                  >
                    <input
                      id="pro-name"
                      type="text"
                      maxLength={120}
                      value={proName}
                      onChange={(e) => {
                        setProName(e.target.value);
                        setProFieldErrors((prev) => ({ ...prev, name: '' }));
                      }}
                      aria-required="true"
                      aria-invalid={Boolean(proFieldErrors.name)}
                      aria-describedby={buildDescribedBy(
                        proFieldErrors.name && 'pro-name-error',
                      )}
                      className={inputClasses(Boolean(proFieldErrors.name))}
                    />
                  </FormField>

                  <FormField
                    id="pro-email"
                    label="E-mail"
                    required
                    error={proFieldErrors.email}
                  >
                    <input
                      id="pro-email"
                      type="email"
                      maxLength={254}
                      value={proEmail}
                      onChange={(e) => {
                        setProEmail(e.target.value);
                        setProFieldErrors((prev) => ({ ...prev, email: '' }));
                      }}
                      aria-required="true"
                      aria-invalid={Boolean(proFieldErrors.email)}
                      aria-describedby={buildDescribedBy(
                        proFieldErrors.email && 'pro-email-error',
                      )}
                      className={inputClasses(Boolean(proFieldErrors.email))}
                    />
                  </FormField>
                </div>
                <div className="flex justify-end">
                  <Button type="submit" size="sm" disabled={isLinkingPro}>
                    {isLinkingPro ? 'Vinculando...' : 'Vincular profissional'}
                  </Button>
                </div>
              </form>

              {professionals.length === 0 ? (
                <EmptyState
                  variant="compact"
                  headingLevel="h3"
                  title="Nenhum profissional vinculado"
                  description="Use o formulário acima para vincular o primeiro profissional desta academia."
                />
              ) : (
                <ul className="space-y-2">
                  {professionals.map((pro) => {
                    const statusMeta = USER_STATUS_META[pro.userStatus];
                    const isEditingThis = editingProId === pro.membershipId;
                    return (
                      <li
                        key={pro.membershipId}
                        className="rounded-xl border border-border-default p-4"
                      >
                        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
                          <div className="min-w-0 space-y-1">
                            {isEditingThis ? (
                              <div className="space-y-1">
                                <div className="flex flex-wrap items-center gap-2">
                                  <label htmlFor={`edit-pro-${pro.membershipId}`} className="sr-only">
                                    Novo nome do profissional
                                  </label>
                                  <input
                                    id={`edit-pro-${pro.membershipId}`}
                                    type="text"
                                    maxLength={120}
                                    value={editingProName}
                                    onChange={(e) => {
                                      setEditingProName(e.target.value);
                                      setEditingProError(null);
                                    }}
                                    aria-invalid={Boolean(editingProError)}
                                    aria-describedby={buildDescribedBy(
                                      editingProError && `edit-pro-error-${pro.membershipId}`,
                                    )}
                                    className={inputClasses(Boolean(editingProError), 'mt-0 w-auto min-w-48')}
                                  />
                                  <Button
                                    size="sm"
                                    disabled={busyProId === pro.membershipId}
                                    onClick={() => handleSaveProName(pro)}
                                  >
                                    Salvar
                                  </Button>
                                  <Button
                                    size="sm"
                                    variant="ghost"
                                    onClick={() => {
                                      setEditingProId(null);
                                      setEditingProError(null);
                                    }}
                                  >
                                    Cancelar
                                  </Button>
                                </div>
                                {editingProError && (
                                  <p
                                    id={`edit-pro-error-${pro.membershipId}`}
                                    role="alert"
                                    className="text-xs font-medium text-danger-text"
                                  >
                                    {editingProError}
                                  </p>
                                )}
                              </div>
                            ) : (
                              <div className="flex flex-wrap items-center gap-2">
                                <span className="break-words font-semibold text-ink">
                                  {pro.name}
                                </span>
                                <Badge variant={pro.active ? 'success' : 'danger'}>
                                  {pro.active ? 'Vínculo ativo' : 'Vínculo inativo'}
                                </Badge>
                                <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                              </div>
                            )}
                            <p className="break-words text-sm text-ink-muted">{pro.email}</p>
                          </div>

                          <div className="flex flex-wrap items-center gap-2">
                            {!isEditingThis && (
                              <Button
                                size="sm"
                                variant="secondary"
                                onClick={() => {
                                  setEditingProId(pro.membershipId);
                                  setEditingProName(pro.name);
                                  setEditingProError(null);
                                }}
                              >
                                Editar nome
                              </Button>
                            )}
                            {pro.active && pro.userStatus === 'PENDING_ACTIVATION' && (
                              <Button
                                size="sm"
                                variant="secondary"
                                disabled={busyProId === pro.membershipId}
                                onClick={() => handleReissueInvite(pro)}
                              >
                                Reemitir convite
                              </Button>
                            )}
                            {confirmToggleProId === pro.membershipId ? (
                              <>
                                <Button
                                  size="sm"
                                  variant={pro.active ? 'danger' : 'primary'}
                                  disabled={busyProId === pro.membershipId}
                                  onClick={() => handleToggleProActive(pro)}
                                >
                                  {pro.active
                                    ? 'Confirmar desativação'
                                    : 'Confirmar reativação'}
                                </Button>
                                <Button
                                  size="sm"
                                  variant="ghost"
                                  onClick={() => setConfirmToggleProId(null)}
                                >
                                  Cancelar
                                </Button>
                              </>
                            ) : (
                              <Button
                                size="sm"
                                variant={pro.active ? 'ghost' : 'secondary'}
                                disabled={busyProId === pro.membershipId}
                                onClick={() => setConfirmToggleProId(pro.membershipId)}
                              >
                                {pro.active ? 'Desativar vínculo' : 'Reativar vínculo'}
                              </Button>
                            )}
                          </div>
                        </div>
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>
          ) : detailTab === 'audit' && auditPage ? (
            <div className="space-y-4">
              {auditPage.items.length === 0 ? (
                <EmptyState
                  variant="compact"
                  headingLevel="h3"
                  title="Sem eventos registrados para esta academia"
                  description="As ações administrativas desta academia aparecerão aqui."
                />
              ) : (
                <>
                  <div className="overflow-x-auto">
                    <table className="w-full min-w-[36rem] border-collapse text-left text-sm">
                      <thead>
                        <tr className="border-b border-border-default text-xs font-semibold tracking-wide text-ink-subtle uppercase">
                          <th className="py-2 pr-4">Data</th>
                          <th className="py-2 pr-4">Ação</th>
                          <th className="py-2 pr-4">Recurso</th>
                          <th className="py-2">Origem</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border-default">
                        {auditPage.items.map((event) => (
                          <tr key={event.id}>
                            <td className="py-2 pr-4 whitespace-nowrap text-ink-muted">
                              {formatAdminDateTime(event.occurredAt)}
                            </td>
                            <td className="py-2 pr-4 font-medium text-ink">
                              {AUDIT_ACTION_LABELS[event.action]}
                            </td>
                            <td className="py-2 pr-4 text-ink-muted">
                              {AUDIT_TARGET_LABELS[event.targetType]}
                            </td>
                            <td className="py-2 text-ink-muted">
                              {AUDIT_ORIGIN_LABELS[event.origin]}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <div className="flex items-center justify-between gap-2 text-xs text-ink-muted">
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
                </>
              )}
            </div>
          ) : null}
          </div>
        </section>
      )}
    </section>
  );
}
