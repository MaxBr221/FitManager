import type { BadgeVariant } from '../components/ui/Badge.tsx';
import type { Equipment, MuscleGroup } from '../student/types.ts';
import type {
  AdministrativeAction,
  AuditOrigin,
  AuditTargetType,
  SubscriptionStatus,
  UserStatus,
} from './types.ts';

export const MUSCLE_GROUP_OPTIONS: readonly { value: MuscleGroup; label: string }[] = [
  { value: 'CHEST', label: 'Peito' },
  { value: 'BACK', label: 'Costas' },
  { value: 'SHOULDERS', label: 'Ombros' },
  { value: 'BICEPS', label: 'Bíceps' },
  { value: 'TRICEPS', label: 'Tríceps' },
  { value: 'FOREARMS', label: 'Antebraço' },
  { value: 'CORE', label: 'Core / Abdômen' },
  { value: 'QUADRICEPS', label: 'Quadríceps' },
  { value: 'HAMSTRINGS', label: 'Posterior de coxa' },
  { value: 'GLUTES', label: 'Glúteos' },
  { value: 'CALVES', label: 'Panturrilha' },
  { value: 'FULL_BODY', label: 'Corpo inteiro' },
  { value: 'CARDIO', label: 'Cardio' },
  { value: 'MOBILITY', label: 'Mobilidade' },
  { value: 'OTHER', label: 'Outro' },
];

export const EQUIPMENT_OPTIONS: readonly { value: Equipment; label: string }[] = [
  { value: 'BARBELL', label: 'Barra' },
  { value: 'DUMBBELL', label: 'Halteres' },
  { value: 'MACHINE', label: 'Máquina' },
  { value: 'CABLE', label: 'Cabo / Polia' },
  { value: 'BODYWEIGHT', label: 'Peso corporal' },
  { value: 'KETTLEBELL', label: 'Kettlebell' },
  { value: 'RESISTANCE_BAND', label: 'Elástico' },
  { value: 'BENCH', label: 'Banco' },
  { value: 'CARDIO_MACHINE', label: 'Aparelho cardio' },
  { value: 'OTHER', label: 'Outro' },
];

export const USER_STATUS_META: Record<UserStatus, { label: string; variant: BadgeVariant }> = {
  ACTIVE: { label: 'Ativa', variant: 'success' },
  INACTIVE: { label: 'Inativa', variant: 'danger' },
  PENDING_ACTIVATION: { label: 'Pendente de ativação', variant: 'warning' },
};

export const AUDIT_ORIGIN_LABELS: Record<AuditOrigin, string> = {
  PLATFORM_ADMIN: 'Administração global',
  ACADEMY_SCOPE: 'Escopo da academia',
};

export const SUBSCRIPTION_STATUS_META: Record<
  SubscriptionStatus,
  { label: string; variant: BadgeVariant }
> = {
  PENDING_PAYMENT: { label: 'Aguardando pagamento', variant: 'warning' },
  ACTIVE: { label: 'Ativa', variant: 'success' },
  PAST_DUE: { label: 'Em atraso', variant: 'danger' },
  CANCELLED: { label: 'Cancelada', variant: 'neutral' },
  EXPIRED: { label: 'Expirada', variant: 'neutral' },
};

export const AUDIT_TARGET_LABELS: Record<AuditTargetType, string> = {
  ACADEMY: 'Academia',
  MEMBERSHIP: 'Vínculo',
  WORKOUT_PLAN: 'Ficha de treino',
  USER: 'Conta de usuário',
  PLAN: 'Plano SaaS',
  SUBSCRIPTION: 'Assinatura',
};

export const AUDIT_ACTION_LABELS: Record<AdministrativeAction, string> = {
  ACADEMY_CREATED: 'Academia criada',
  ACADEMY_UPDATED: 'Academia atualizada',
  ACADEMY_DEACTIVATED: 'Academia desativada',
  ACADEMY_REACTIVATED: 'Academia reativada',
  ACADEMY_PLAN_ASSIGNED: 'Plano atribuído à academia',
  PROFESSIONAL_LINKED: 'Profissional vinculado',
  STUDENT_LINKED: 'Aluno vinculado',
  PROFESSIONAL_UPDATED: 'Profissional atualizado',
  PROFESSIONAL_INVITE_REISSUED: 'Convite reemitido',
  PROFESSIONAL_DEACTIVATED: 'Profissional desativado',
  PROFESSIONAL_REACTIVATED: 'Profissional reativado',
  STUDENT_DEACTIVATED: 'Aluno desativado',
  STUDENT_REACTIVATED: 'Aluno reativado',
  WORKOUT_PLAN_CREATED: 'Ficha criada',
  WORKOUT_PLAN_UPDATED: 'Ficha atualizada',
  WORKOUT_PLAN_RELEASED: 'Ficha liberada',
  WORKOUT_PLAN_ARCHIVED: 'Ficha arquivada',
  WORKOUT_PLAN_DUPLICATED: 'Ficha duplicada',
  USER_DEACTIVATED: 'Conta desativada',
  USER_REACTIVATED: 'Conta reativada',
  PLAN_CREATED: 'Plano criado',
  PLAN_UPDATED: 'Plano atualizado',
  PLAN_DEACTIVATED: 'Plano desativado',
  PLAN_REACTIVATED: 'Plano reativado',
  SUBSCRIPTION_CREATED: 'Assinatura criada',
  SUBSCRIPTION_ACTIVATED: 'Assinatura ativada',
  SUBSCRIPTION_MARKED_PAST_DUE: 'Assinatura em atraso',
  SUBSCRIPTION_CANCELLED: 'Assinatura cancelada',
  SUBSCRIPTION_EXPIRED: 'Assinatura expirada',
};

export const AUDIT_TARGET_OPTIONS = (
  Object.keys(AUDIT_TARGET_LABELS) as AuditTargetType[]
).map((value) => ({ value, label: AUDIT_TARGET_LABELS[value] }));

export const AUDIT_ACTION_OPTIONS = (
  Object.keys(AUDIT_ACTION_LABELS) as AdministrativeAction[]
).map((value) => ({ value, label: AUDIT_ACTION_LABELS[value] }));

const fullDateTimeFormatter = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

export function formatAdminDateTime(isoInstant: string | null): string {
  if (!isoInstant) {
    return '—';
  }
  const date = new Date(isoInstant);
  if (Number.isNaN(date.getTime())) {
    return isoInstant;
  }
  return fullDateTimeFormatter.format(date);
}

export function shortenId(id: string | null): string {
  if (!id) {
    return 'Global';
  }
  return id.length > 13 ? `${id.slice(0, 8)}…` : id;
}

const currencyFormatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

export function formatPriceBrl(value: number): string {
  return currencyFormatter.format(value);
}

export function formatPlanLimit(limit: number | null): string {
  return limit === null ? 'Ilimitado' : String(limit);
}
