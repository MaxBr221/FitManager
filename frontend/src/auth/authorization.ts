import type {
  ActiveMembershipSummary,
  AuthenticatedUser,
  MembershipRole,
  RouteRequirement,
} from './types.ts';

export const STUDENT_SESSION_BASE = '/aluno/sessoes';

export const ROUTES = {
  root: '/',
  login: '/login',
  admin: '/admin',
  adminAcademies: '/admin/academias',
  adminPlans: '/admin/planos',
  adminSubscriptions: '/admin/assinaturas',
  adminExercises: '/admin/exercicios',
  adminUsersAudit: '/admin/contas',
  professional: '/profissional',
  professionalStudents: '/profissional/alunos',
  professionalWorkoutPlans: '/profissional/fichas',
  professionalExercises: '/profissional/exercicios',
  professionalAssessments: '/profissional/avaliacoes',
  professionalExerciseRequests: '/profissional/solicitacoes',
  student: '/aluno',
  studentWorkoutPlan: '/aluno/ficha',
  studentWorkoutDay: '/aluno/ficha/treinos/:workoutDayId',
  studentSession: `${STUDENT_SESSION_BASE}/:sessionId`,
  studentHistory: '/aluno/historico',
  studentFrequency: '/aluno/frequencia',
  studentAssessments: '/aluno/avaliacoes',
  studentNotifications: '/aluno/notificacoes',
  studentReminders: '/aluno/lembretes',
  studentExerciseRequests: '/aluno/solicitacoes',
  accessDenied: '/acesso-negado',
} as const;

export function buildStudentWorkoutDayRoute(workoutDayId: string): string {
  return `/aluno/ficha/treinos/${encodeURIComponent(workoutDayId)}`;
}

export function buildStudentSessionRoute(sessionId: string): string {
  return `${STUDENT_SESSION_BASE}/${encodeURIComponent(sessionId)}`;
}

const CONTROL_CHAR_REGEX = /[\u0000-\u001f\u007f]/;

export function hasRole(
  user: AuthenticatedUser,
  role: MembershipRole,
): boolean {
  return user.memberships.some((membership) => membership.role === role);
}

export function getMembershipsForRole(
  user: AuthenticatedUser,
  role: MembershipRole,
): ActiveMembershipSummary[] {
  return user.memberships.filter((membership) => membership.role === role);
}

export function meetsRequirement(
  user: AuthenticatedUser,
  requirement: RouteRequirement,
): boolean {
  if (requirement.kind === 'platformAdmin') {
    return user.platformAdmin;
  }
  return hasRole(user, requirement.role);
}

export function getDefaultRoleForUser(
  user: AuthenticatedUser,
): MembershipRole | null {
  if (user.platformAdmin) {
    return null;
  }
  if (hasRole(user, 'PROFESSIONAL')) {
    return 'PROFESSIONAL';
  }
  if (hasRole(user, 'STUDENT')) {
    return 'STUDENT';
  }
  return null;
}

export function getDefaultRouteForUser(user: AuthenticatedUser): string {
  if (user.platformAdmin) {
    return ROUTES.admin;
  }
  if (hasRole(user, 'PROFESSIONAL')) {
    return ROUTES.professional;
  }
  if (hasRole(user, 'STUDENT')) {
    return ROUTES.student;
  }
  return ROUTES.accessDenied;
}

export function resolveSelectedAcademyId(
  user: AuthenticatedUser,
  preferredAcademyId: string | null,
  preferredRole?: MembershipRole | null,
): string | null {
  if (user.memberships.length === 0) {
    return null;
  }
  const rolePool = preferredRole
    ? getMembershipsForRole(user, preferredRole)
    : [];
  const pool = rolePool.length > 0 ? rolePool : user.memberships;

  if (
    preferredAcademyId &&
    pool.some((membership) => membership.academyId === preferredAcademyId)
  ) {
    return preferredAcademyId;
  }
  return pool[0].academyId;
}

/**
 * Aceita apenas caminhos relativos internos para impedir open-redirect após o login.
 */
export function resolveSafeRedirectPath(
  rawPath: unknown,
  fallbackPath: string,
): string {
  if (typeof rawPath !== 'string') {
    return fallbackPath;
  }
  const trimmed = rawPath.trim();
  if (
    trimmed.length === 0 ||
    CONTROL_CHAR_REGEX.test(trimmed) ||
    !trimmed.startsWith('/') ||
    trimmed.startsWith('//') ||
    trimmed.includes('\\')
  ) {
    return fallbackPath;
  }

  let parsed: URL;
  try {
    parsed = new URL(trimmed, 'https://local.invalid');
  } catch {
    return fallbackPath;
  }
  if (parsed.origin !== 'https://local.invalid') {
    return fallbackPath;
  }

  if (
    parsed.pathname === ROUTES.login ||
    parsed.pathname.startsWith(`${ROUTES.login}/`)
  ) {
    return fallbackPath;
  }
  return `${parsed.pathname}${parsed.search}${parsed.hash}`;
}
