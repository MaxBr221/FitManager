import { ROUTES, STUDENT_SESSION_BASE } from '../auth/authorization.ts';

export type MobileStudentNavKey = 'home' | 'plan' | 'history' | 'frequency';

export type StudentNavKey =
  | MobileStudentNavKey
  | 'assessments'
  | 'notifications'
  | 'reminders';

export interface StudentNavItemDefinition<K extends StudentNavKey = StudentNavKey> {
  key: K;
  to: string;
  label: string;
  showInMobileBottomNav: boolean;
  isActive: (pathname: string) => boolean;
}

function matchesPrefix(pathname: string, base: string): boolean {
  return pathname === base || pathname.startsWith(`${base}/`);
}

/**
 * Fonte única de verdade para a navegação da Área do Aluno (UX-03).
 * Compartilhada entre `StudentDesktopNav` (7 links) e `StudentBottomNav` (4 principais).
 */
export const STUDENT_NAV_ITEMS: readonly StudentNavItemDefinition[] = [
  {
    key: 'home',
    to: ROUTES.student,
    label: 'Início',
    showInMobileBottomNav: true,
    isActive: (pathname) => pathname === ROUTES.student,
  },
  {
    key: 'plan',
    to: ROUTES.studentWorkoutPlan,
    label: 'Ficha',
    showInMobileBottomNav: true,
    isActive: (pathname) => matchesPrefix(pathname, ROUTES.studentWorkoutPlan),
  },
  {
    key: 'history',
    to: ROUTES.studentHistory,
    label: 'Histórico',
    showInMobileBottomNav: true,
    isActive: (pathname) =>
      matchesPrefix(pathname, ROUTES.studentHistory) ||
      matchesPrefix(pathname, STUDENT_SESSION_BASE),
  },
  {
    key: 'frequency',
    to: ROUTES.studentFrequency,
    label: 'Frequência',
    showInMobileBottomNav: true,
    isActive: (pathname) => matchesPrefix(pathname, ROUTES.studentFrequency),
  },
  {
    key: 'assessments',
    to: ROUTES.studentAssessments,
    label: 'Avaliações',
    showInMobileBottomNav: false,
    isActive: (pathname) => matchesPrefix(pathname, ROUTES.studentAssessments),
  },
  {
    key: 'notifications',
    to: ROUTES.studentNotifications,
    label: 'Notificações',
    showInMobileBottomNav: false,
    isActive: (pathname) => matchesPrefix(pathname, ROUTES.studentNotifications),
  },
  {
    key: 'reminders',
    to: ROUTES.studentReminders,
    label: 'Lembretes',
    showInMobileBottomNav: false,
    isActive: (pathname) => matchesPrefix(pathname, ROUTES.studentReminders),
  },
];

export const STUDENT_MOBILE_NAV_ITEMS: readonly StudentNavItemDefinition<MobileStudentNavKey>[] =
  STUDENT_NAV_ITEMS.filter(
    (item): item is StudentNavItemDefinition<MobileStudentNavKey> =>
      item.showInMobileBottomNav,
  );
