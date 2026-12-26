import type { Equipment, MuscleGroup } from '../student/types.ts';

export type UserStatus = 'PENDING_ACTIVATION' | 'ACTIVE' | 'INACTIVE';

export type AuditOrigin = 'PLATFORM_ADMIN' | 'ACADEMY_SCOPE';

export type AuditTargetType =
  | 'ACADEMY'
  | 'MEMBERSHIP'
  | 'WORKOUT_PLAN'
  | 'USER'
  | 'PLAN'
  | 'SUBSCRIPTION';

export type SubscriptionStatus =
  | 'PENDING_PAYMENT'
  | 'ACTIVE'
  | 'PAST_DUE'
  | 'CANCELLED'
  | 'EXPIRED';

export interface SubscriptionResponse {
  id: string;
  academyId: string;
  planId: string;
  status: SubscriptionStatus;
  gatewayProvider: string;
  externalSubscriptionId: string | null;
  checkoutUrl: string | null;
  amountBrl: number;
  currentPeriodStart: string | null;
  currentPeriodEnd: string | null;
  pastDueSince?: string | null;
  cancelledAt: string | null;
  cancellationReason?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PlanCommercialBreakdown {
  planId: string;
  planCode: string;
  planName: string;
  activeCount: number;
  pastDueCount: number;
  mrrBrl: number;
}

export interface CommercialReportResponse {
  mrrBrl: number;
  pastDueAmountBrl: number;
  activeSubscriptions: number;
  pendingPaymentSubscriptions: number;
  pastDueSubscriptions: number;
  cancelledSubscriptions: number;
  expiredSubscriptions: number;
  totalSubscriptions: number;
  delinquencyRatePercent: number;
  churnRatePercent: number;
  byPlan: PlanCommercialBreakdown[];
  generatedAt: string;
}

export interface ExpireOverdueSubscriptionsResponse {
  expiredCount: number;
  graceDays: number;
}

export interface SubscriptionPageResponse {
  items: SubscriptionResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type AdministrativeAction =
  | 'ACADEMY_CREATED'
  | 'ACADEMY_UPDATED'
  | 'ACADEMY_DEACTIVATED'
  | 'ACADEMY_REACTIVATED'
  | 'ACADEMY_PLAN_ASSIGNED'
  | 'PROFESSIONAL_LINKED'
  | 'STUDENT_LINKED'
  | 'PROFESSIONAL_UPDATED'
  | 'PROFESSIONAL_INVITE_REISSUED'
  | 'PROFESSIONAL_DEACTIVATED'
  | 'PROFESSIONAL_REACTIVATED'
  | 'STUDENT_DEACTIVATED'
  | 'STUDENT_REACTIVATED'
  | 'WORKOUT_PLAN_CREATED'
  | 'WORKOUT_PLAN_UPDATED'
  | 'WORKOUT_PLAN_RELEASED'
  | 'WORKOUT_PLAN_ARCHIVED'
  | 'WORKOUT_PLAN_DUPLICATED'
  | 'USER_DEACTIVATED'
  | 'USER_REACTIVATED'
  | 'PLAN_CREATED'
  | 'PLAN_UPDATED'
  | 'PLAN_DEACTIVATED'
  | 'PLAN_REACTIVATED'
  | 'SUBSCRIPTION_CREATED'
  | 'SUBSCRIPTION_ACTIVATED'
  | 'SUBSCRIPTION_MARKED_PAST_DUE'
  | 'SUBSCRIPTION_CANCELLED'
  | 'SUBSCRIPTION_EXPIRED';

export interface AcademyResponse {
  id: string;
  name: string;
  email: string | null;
  phone: string | null;
  address: string | null;
  active: boolean;
  planId?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PlanResponse {
  id: string;
  code: string;
  name: string;
  description: string | null;
  monthlyPriceBrl: number;
  maxActiveStudents: number | null;
  maxActiveProfessionals: number | null;
  maxCustomExercises: number | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SavePlanPayload {
  code: string;
  name: string;
  description?: string | null;
  monthlyPriceBrl: number;
  maxActiveStudents: number | null;
  maxActiveProfessionals: number | null;
  maxCustomExercises: number | null;
}

export interface AcademyPlanUsageResponse {
  academyId: string;
  plan: PlanResponse | null;
  activeStudents: number;
  activeProfessionals: number;
  activeCustomExercises: number;
  generatedAt: string;
}

export interface SaveAcademyPayload {
  name: string;
  email?: string | null;
  phone?: string | null;
  address?: string | null;
}

export interface RoleMembershipSummary {
  total: number;
  active: number;
  inactive: number;
  pendingActivation: number;
}

export interface AcademyOverviewResponse {
  academy: AcademyResponse;
  professionals: RoleMembershipSummary;
  students: RoleMembershipSummary;
  generatedAt: string;
}

export interface ProfessionalResponse {
  membershipId: string;
  userId: string;
  academyId: string;
  name: string;
  email: string;
  role: 'PROFESSIONAL' | 'STUDENT';
  active: boolean;
  userStatus: UserStatus;
  createdAt: string;
  updatedAt: string;
  deactivatedAt: string | null;
}

export interface LinkProfessionalPayload {
  name: string;
  email: string;
}

export interface ProfessionalMembershipResponse {
  membershipId: string;
  userId: string;
  academyId: string;
  role: 'PROFESSIONAL' | 'STUDENT';
  userStatus: UserStatus;
  activationRequired: boolean;
  activationToken: string | null;
  expiresAt: string | null;
}

export interface UpdateProfessionalPayload {
  name: string;
}

export interface ReissueProfessionalInviteResponse {
  membershipId: string;
  userId: string;
  academyId: string;
  userStatus: UserStatus;
  activationToken: string;
  expiresAt: string;
}

export interface StandardExerciseResponse {
  id: string;
  name: string;
  muscleGroup: MuscleGroup | null;
  equipment: Equipment | null;
  description: string | null;
  videoUrl: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
  deactivatedAt: string | null;
}

export interface SaveStandardExercisePayload {
  name: string;
  muscleGroup?: MuscleGroup | null;
  equipment?: Equipment | null;
  description?: string | null;
  videoUrl?: string | null;
}

export interface UpdateExerciseVideoPayload {
  videoUrl?: string | null;
}

export type VideoProvider = 'YOUTUBE' | 'VIMEO';

export interface ExerciseVideoAssetResponse {
  id: string;
  exerciseId: string;
  provider: VideoProvider;
  externalVideoId: string;
  embedUrl: string;
  externalUrl: string;
  title: string | null;
  durationSeconds: number | null;
  primary: boolean;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateExerciseVideoAssetPayload {
  videoUrl: string;
  title?: string | null;
  durationSeconds?: number | null;
  setPrimary?: boolean;
}

export interface AdminUserResponse {
  id: string;
  name: string;
  email: string;
  status: UserStatus;
  platformAdmin: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface AdminUserPageResponse {
  items: AdminUserResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AdministrativeAuditEventResponse {
  id: string;
  occurredAt: string;
  actorUserId: string;
  origin: AuditOrigin;
  academyId: string | null;
  action: AdministrativeAction;
  targetType: AuditTargetType;
  targetId: string;
}

export interface AdministrativeAuditEventPageResponse {
  items: AdministrativeAuditEventResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type AdminSectionResult<T> =
  | { status: 'ok'; data: T }
  | { status: 'error'; message: string };

export interface AdminOverviewData {
  academies: AdminSectionResult<AcademyResponse[]>;
  exercises: AdminSectionResult<StandardExerciseResponse[]>;
  users: AdminSectionResult<AdminUserPageResponse>;
  auditEvents: AdminSectionResult<AdministrativeAuditEventPageResponse>;
}
