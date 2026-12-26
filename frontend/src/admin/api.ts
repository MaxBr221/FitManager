import {
  ApiError,
  buildAuthHeaders,
  isAbortError,
  normalizeNetworkError,
  parseErrorResponse,
  parseJsonSafe,
} from '../auth/api.ts';
import { env } from '../config/env.ts';
import type {
  AcademyOverviewResponse,
  AcademyPlanUsageResponse,
  AcademyResponse,
  AdminOverviewData,
  AdminUserPageResponse,
  AdminUserResponse,
  AdministrativeAction,
  AdministrativeAuditEventPageResponse,
  AuditTargetType,
  CommercialReportResponse,
  CreateExerciseVideoAssetPayload,
  ExerciseVideoAssetResponse,
  ExpireOverdueSubscriptionsResponse,
  LinkProfessionalPayload,
  PlanResponse,
  ProfessionalMembershipResponse,
  ProfessionalResponse,
  ReissueProfessionalInviteResponse,
  SaveAcademyPayload,
  SavePlanPayload,
  SaveStandardExercisePayload,
  StandardExerciseResponse,
  SubscriptionPageResponse,
  SubscriptionResponse,
  SubscriptionStatus,
  UpdateExerciseVideoPayload,
  UpdateProfessionalPayload,
  UserStatus,
} from './types.ts';

export interface AdminRequestOptions {
  accessToken: string;
  signal?: AbortSignal;
}

export interface ListAdminUsersParams {
  status?: UserStatus | null;
  page?: number;
  size?: number;
}

export interface ListAdminAuditParams {
  academyId?: string | null;
  targetType?: AuditTargetType | null;
  action?: AdministrativeAction | null;
  page?: number;
  size?: number;
}

/**
 * Cliente HTTP estritamente global para `/api/v1/admin/**` (SAAS-04, ADR-0001).
 * Nunca envia o cabeçalho `X-Academy-Id`.
 */
async function adminRequestJson<T>(
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
  path: string,
  options: AdminRequestOptions,
  body?: unknown,
): Promise<T> {
  const headers: Record<string, string> = {
    Accept: 'application/json, application/problem+json',
    ...buildAuthHeaders(options.accessToken, null),
  };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  let response: Response;
  try {
    response = await fetch(`${env.apiBaseUrl}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: options.signal,
    });
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const data = await parseJsonSafe(
    response,
    'Resposta inválida recebida do servidor.',
  );
  return data as T;
}

function buildQueryString(
  entries: Record<string, string | number | boolean | null | undefined>,
): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(entries)) {
    if (value !== null && value !== undefined && value !== '') {
      params.set(key, String(value));
    }
  }
  const qs = params.toString();
  return qs ? `?${qs}` : '';
}

function toSectionResult<T>(
  settled: PromiseSettledResult<T>,
  fallbackMessage: string,
): { status: 'ok'; data: T } | { status: 'error'; message: string } {
  if (settled.status === 'fulfilled') {
    return { status: 'ok', data: settled.value };
  }
  const reason: unknown = settled.reason;
  if (reason instanceof ApiError) {
    return { status: 'error', message: reason.message };
  }
  return { status: 'error', message: fallbackMessage };
}

function rethrowIfUnauthorizedOrAbort(results: PromiseSettledResult<unknown>[]): void {
  for (const result of results) {
    if (result.status === 'rejected') {
      const reason: unknown = result.reason;
      if (isAbortError(reason) || (reason instanceof ApiError && reason.status === 401)) {
        throw reason;
      }
    }
  }
}

/* ── Academias (ACA-01, ACA-05, ACA-06) ─────────────────────────────────── */

export function listAcademies(
  options: AdminRequestOptions,
  active?: boolean | null,
): Promise<AcademyResponse[]> {
  const qs = buildQueryString({ active: active ?? undefined });
  return adminRequestJson<AcademyResponse[]>(
    'GET',
    `/api/v1/admin/academies${qs}`,
    options,
  );
}

export function createAcademy(
  options: AdminRequestOptions,
  payload: SaveAcademyPayload,
): Promise<AcademyResponse> {
  return adminRequestJson<AcademyResponse>(
    'POST',
    '/api/v1/admin/academies',
    options,
    payload,
  );
}

export function updateAcademy(
  options: AdminRequestOptions,
  academyId: string,
  payload: SaveAcademyPayload,
): Promise<AcademyResponse> {
  return adminRequestJson<AcademyResponse>(
    'PUT',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}`,
    options,
    payload,
  );
}

export function deactivateAcademy(
  options: AdminRequestOptions,
  academyId: string,
): Promise<AcademyResponse> {
  return adminRequestJson<AcademyResponse>(
    'PATCH',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/deactivate`,
    options,
  );
}

export function reactivateAcademy(
  options: AdminRequestOptions,
  academyId: string,
): Promise<AcademyResponse> {
  return adminRequestJson<AcademyResponse>(
    'PATCH',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/reactivate`,
    options,
  );
}

export function getAcademyOverview(
  options: AdminRequestOptions,
  academyId: string,
): Promise<AcademyOverviewResponse> {
  return adminRequestJson<AcademyOverviewResponse>(
    'GET',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/overview`,
    options,
  );
}

export function listAcademyAuditEvents(
  options: AdminRequestOptions,
  academyId: string,
  page = 0,
  size = 10,
): Promise<AdministrativeAuditEventPageResponse> {
  const qs = buildQueryString({ page, size });
  return adminRequestJson<AdministrativeAuditEventPageResponse>(
    'GET',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/audit-events${qs}`,
    options,
  );
}

/* ── Profissionais vinculados à academia (ACA-02..ACA-04) ───────────────── */

export function listAcademyProfessionals(
  options: AdminRequestOptions,
  academyId: string,
): Promise<ProfessionalResponse[]> {
  return adminRequestJson<ProfessionalResponse[]>(
    'GET',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/professionals`,
    options,
  );
}

export function linkAcademyProfessional(
  options: AdminRequestOptions,
  academyId: string,
  payload: LinkProfessionalPayload,
): Promise<ProfessionalMembershipResponse> {
  return adminRequestJson<ProfessionalMembershipResponse>(
    'POST',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/professionals`,
    options,
    payload,
  );
}

export function updateAcademyProfessional(
  options: AdminRequestOptions,
  academyId: string,
  membershipId: string,
  payload: UpdateProfessionalPayload,
): Promise<ProfessionalResponse> {
  return adminRequestJson<ProfessionalResponse>(
    'PUT',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/professionals/${encodeURIComponent(membershipId)}`,
    options,
    payload,
  );
}

export function reissueProfessionalInvite(
  options: AdminRequestOptions,
  academyId: string,
  membershipId: string,
): Promise<ReissueProfessionalInviteResponse> {
  return adminRequestJson<ReissueProfessionalInviteResponse>(
    'POST',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/professionals/${encodeURIComponent(membershipId)}/reissue-invite`,
    options,
  );
}

export function deactivateAcademyProfessional(
  options: AdminRequestOptions,
  academyId: string,
  membershipId: string,
): Promise<ProfessionalResponse> {
  return adminRequestJson<ProfessionalResponse>(
    'PATCH',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/professionals/${encodeURIComponent(membershipId)}/deactivate`,
    options,
  );
}

export function reactivateAcademyProfessional(
  options: AdminRequestOptions,
  academyId: string,
  membershipId: string,
): Promise<ProfessionalResponse> {
  return adminRequestJson<ProfessionalResponse>(
    'PATCH',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/professionals/${encodeURIComponent(membershipId)}/reactivate`,
    options,
  );
}

/* ── Biblioteca padrão global (EXE-02..EXE-04, EXE-07) ──────────────────── */

export function listStandardExercises(
  options: AdminRequestOptions,
  active?: boolean | null,
): Promise<StandardExerciseResponse[]> {
  const qs = buildQueryString({ active: active ?? undefined });
  return adminRequestJson<StandardExerciseResponse[]>(
    'GET',
    `/api/v1/admin/exercises${qs}`,
    options,
  );
}

export function createStandardExercise(
  options: AdminRequestOptions,
  payload: SaveStandardExercisePayload,
): Promise<StandardExerciseResponse> {
  return adminRequestJson<StandardExerciseResponse>(
    'POST',
    '/api/v1/admin/exercises',
    options,
    payload,
  );
}

export function updateStandardExercise(
  options: AdminRequestOptions,
  exerciseId: string,
  payload: SaveStandardExercisePayload,
): Promise<StandardExerciseResponse> {
  return adminRequestJson<StandardExerciseResponse>(
    'PUT',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}`,
    options,
    payload,
  );
}

export function updateStandardExerciseVideo(
  options: AdminRequestOptions,
  exerciseId: string,
  payload: UpdateExerciseVideoPayload,
): Promise<StandardExerciseResponse> {
  return adminRequestJson<StandardExerciseResponse>(
    'PATCH',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}/video`,
    options,
    payload,
  );
}

export function deactivateStandardExercise(
  options: AdminRequestOptions,
  exerciseId: string,
): Promise<StandardExerciseResponse> {
  return adminRequestJson<StandardExerciseResponse>(
    'PATCH',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}/deactivate`,
    options,
  );
}

export function reactivateStandardExercise(
  options: AdminRequestOptions,
  exerciseId: string,
): Promise<StandardExerciseResponse> {
  return adminRequestJson<StandardExerciseResponse>(
    'PATCH',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}/reactivate`,
    options,
  );
}

/* ── Vídeos externos de exercícios padrão (EXE-08) ──────────────────────── */

export function listStandardExerciseVideoAssets(
  options: AdminRequestOptions,
  exerciseId: string,
): Promise<ExerciseVideoAssetResponse[]> {
  return adminRequestJson<ExerciseVideoAssetResponse[]>(
    'GET',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}/video-assets`,
    options,
  );
}

export function createStandardExerciseVideoAsset(
  options: AdminRequestOptions,
  exerciseId: string,
  payload: CreateExerciseVideoAssetPayload,
): Promise<ExerciseVideoAssetResponse> {
  return adminRequestJson<ExerciseVideoAssetResponse>(
    'POST',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}/video-assets`,
    options,
    payload,
  );
}

export function setPrimaryStandardExerciseVideoAsset(
  options: AdminRequestOptions,
  exerciseId: string,
  assetId: string,
): Promise<ExerciseVideoAssetResponse> {
  return adminRequestJson<ExerciseVideoAssetResponse>(
    'PATCH',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}/video-assets/${encodeURIComponent(assetId)}/primary`,
    options,
  );
}

export function deleteStandardExerciseVideoAsset(
  options: AdminRequestOptions,
  exerciseId: string,
  assetId: string,
): Promise<void> {
  return adminRequestJson<void>(
    'DELETE',
    `/api/v1/admin/exercises/${encodeURIComponent(exerciseId)}/video-assets/${encodeURIComponent(assetId)}`,
    options,
  );
}

/* ── Contas de usuário globais (AUT-09) ─────────────────────────────────── */

export function listAdminUsers(
  options: AdminRequestOptions,
  params: ListAdminUsersParams = {},
): Promise<AdminUserPageResponse> {
  const qs = buildQueryString({
    status: params.status ?? undefined,
    page: params.page ?? 0,
    size: params.size ?? 20,
  });
  return adminRequestJson<AdminUserPageResponse>(
    'GET',
    `/api/v1/admin/users${qs}`,
    options,
  );
}

export function deactivateAdminUser(
  options: AdminRequestOptions,
  userId: string,
): Promise<AdminUserResponse> {
  return adminRequestJson<AdminUserResponse>(
    'PATCH',
    `/api/v1/admin/users/${encodeURIComponent(userId)}/deactivate`,
    options,
  );
}

export function reactivateAdminUser(
  options: AdminRequestOptions,
  userId: string,
): Promise<AdminUserResponse> {
  return adminRequestJson<AdminUserResponse>(
    'PATCH',
    `/api/v1/admin/users/${encodeURIComponent(userId)}/reactivate`,
    options,
  );
}

/* ── Auditoria global sem PII (SEG-10) ──────────────────────────────────── */

export function listGlobalAuditEvents(
  options: AdminRequestOptions,
  params: ListAdminAuditParams = {},
): Promise<AdministrativeAuditEventPageResponse> {
  const qs = buildQueryString({
    academyId: params.academyId ?? undefined,
    targetType: params.targetType ?? undefined,
    action: params.action ?? undefined,
    page: params.page ?? 0,
    size: params.size ?? 20,
  });
  return adminRequestJson<AdministrativeAuditEventPageResponse>(
    'GET',
    `/api/v1/admin/audit-events${qs}`,
    options,
  );
}

/* ── Planos e Limites SaaS (SAAS-05) ────────────────────────────────────── */

export function listPlans(
  options: AdminRequestOptions,
  active?: boolean | null,
): Promise<PlanResponse[]> {
  const qs = buildQueryString({ active: active ?? undefined });
  return adminRequestJson<PlanResponse[]>(
    'GET',
    `/api/v1/admin/plans${qs}`,
    options,
  );
}

export function createPlan(
  options: AdminRequestOptions,
  payload: SavePlanPayload,
): Promise<PlanResponse> {
  return adminRequestJson<PlanResponse>(
    'POST',
    '/api/v1/admin/plans',
    options,
    payload,
  );
}

export function updatePlan(
  options: AdminRequestOptions,
  planId: string,
  payload: SavePlanPayload,
): Promise<PlanResponse> {
  return adminRequestJson<PlanResponse>(
    'PUT',
    `/api/v1/admin/plans/${encodeURIComponent(planId)}`,
    options,
    payload,
  );
}

export function deactivatePlan(
  options: AdminRequestOptions,
  planId: string,
): Promise<PlanResponse> {
  return adminRequestJson<PlanResponse>(
    'PATCH',
    `/api/v1/admin/plans/${encodeURIComponent(planId)}/deactivate`,
    options,
  );
}

export function reactivatePlan(
  options: AdminRequestOptions,
  planId: string,
): Promise<PlanResponse> {
  return adminRequestJson<PlanResponse>(
    'PATCH',
    `/api/v1/admin/plans/${encodeURIComponent(planId)}/reactivate`,
    options,
  );
}

export function getAcademyPlanUsage(
  options: AdminRequestOptions,
  academyId: string,
): Promise<AcademyPlanUsageResponse> {
  return adminRequestJson<AcademyPlanUsageResponse>(
    'GET',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/plan-usage`,
    options,
  );
}

export function assignAcademyPlan(
  options: AdminRequestOptions,
  academyId: string,
  planId: string | null,
): Promise<AcademyResponse> {
  return adminRequestJson<AcademyResponse>(
    'PATCH',
    `/api/v1/admin/academies/${encodeURIComponent(academyId)}/plan`,
    options,
    { planId },
  );
}

/* ── Assinaturas SaaS (SAAS-06) ─────────────────────────────────────────── */

export interface ListSubscriptionsParams {
  academyId?: string | null;
  status?: SubscriptionStatus | null;
  page?: number;
  size?: number;
}

export function listSubscriptions(
  options: AdminRequestOptions,
  params: ListSubscriptionsParams = {},
): Promise<SubscriptionPageResponse> {
  const qs = buildQueryString({
    academyId: params.academyId ?? undefined,
    status: params.status ?? undefined,
    page: params.page ?? 0,
    size: params.size ?? 20,
  });
  return adminRequestJson<SubscriptionPageResponse>(
    'GET',
    `/api/v1/admin/subscriptions${qs}`,
    options,
  );
}

export function createSubscription(
  options: AdminRequestOptions,
  academyId: string,
  planId: string,
): Promise<SubscriptionResponse> {
  return adminRequestJson<SubscriptionResponse>(
    'POST',
    '/api/v1/admin/subscriptions',
    options,
    { academyId, planId },
  );
}

export function cancelSubscription(
  options: AdminRequestOptions,
  subscriptionId: string,
  reason?: string | null,
): Promise<SubscriptionResponse> {
  const trimmed = reason?.trim();
  return adminRequestJson<SubscriptionResponse>(
    'PATCH',
    `/api/v1/admin/subscriptions/${encodeURIComponent(subscriptionId)}/cancel`,
    options,
    trimmed ? { reason: trimmed } : {},
  );
}

export function markSubscriptionPastDue(
  options: AdminRequestOptions,
  subscriptionId: string,
): Promise<SubscriptionResponse> {
  return adminRequestJson<SubscriptionResponse>(
    'PATCH',
    `/api/v1/admin/subscriptions/${encodeURIComponent(subscriptionId)}/mark-past-due`,
    options,
  );
}

export function confirmSubscriptionPayment(
  options: AdminRequestOptions,
  subscriptionId: string,
): Promise<SubscriptionResponse> {
  return adminRequestJson<SubscriptionResponse>(
    'PATCH',
    `/api/v1/admin/subscriptions/${encodeURIComponent(subscriptionId)}/confirm-payment`,
    options,
  );
}

export function expireOverdueSubscriptions(
  options: AdminRequestOptions,
  graceDays = 15,
): Promise<ExpireOverdueSubscriptionsResponse> {
  const qs = buildQueryString({ graceDays });
  return adminRequestJson<ExpireOverdueSubscriptionsResponse>(
    'POST',
    `/api/v1/admin/subscriptions/expire-overdue${qs}`,
    options,
  );
}

export function getCommercialReportSummary(
  options: AdminRequestOptions,
): Promise<CommercialReportResponse> {
  return adminRequestJson<CommercialReportResponse>(
    'GET',
    '/api/v1/admin/billing/reports/summary',
    options,
  );
}

/* ── Visão consolidada inicial ──────────────────────────────────────────── */

export async function fetchAdminOverview(
  options: AdminRequestOptions,
): Promise<AdminOverviewData> {
  const results = await Promise.allSettled([
    listAcademies(options),
    listStandardExercises(options),
    listAdminUsers(options, { page: 0, size: 1 }),
    listGlobalAuditEvents(options, { page: 0, size: 5 }),
  ]);

  rethrowIfUnauthorizedOrAbort(results);

  return {
    academies: toSectionResult(
      results[0],
      'Não foi possível carregar as academias.',
    ),
    exercises: toSectionResult(
      results[1],
      'Não foi possível carregar a biblioteca padrão.',
    ),
    users: toSectionResult(
      results[2],
      'Não foi possível carregar o total de contas.',
    ),
    auditEvents: toSectionResult(
      results[3],
      'Não foi possível carregar os eventos de auditoria.',
    ),
  };
}
