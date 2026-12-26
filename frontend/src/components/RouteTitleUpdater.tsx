import { useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { ROUTES, STUDENT_SESSION_BASE } from '../auth/authorization.ts';

const APP_NAME = 'FitManager';
const STUDENT_WORKOUT_DAY_PREFIX = `${ROUTES.studentWorkoutPlan}/treinos/`;
const STUDENT_SESSION_PREFIX = `${STUDENT_SESSION_BASE}/`;

export function resolveDocumentTitle(pathname: string): string {
  const normalized =
    pathname.length > 1 ? pathname.replace(/\/+$/, '') : pathname;

  switch (normalized) {
    case ROUTES.login:
      return `Entrar · ${APP_NAME}`;
    case ROUTES.accessDenied:
      return `Acesso negado · ${APP_NAME}`;
    case ROUTES.admin:
      return `Administração · ${APP_NAME}`;
    case ROUTES.adminAcademies:
      return `Academias · Administração · ${APP_NAME}`;
    case ROUTES.adminPlans:
      return `Planos · Administração · ${APP_NAME}`;
    case ROUTES.adminSubscriptions:
      return `Assinaturas · Administração · ${APP_NAME}`;
    case ROUTES.adminExercises:
      return `Biblioteca padrão · Administração · ${APP_NAME}`;
    case ROUTES.adminUsersAudit:
      return `Contas e auditoria · Administração · ${APP_NAME}`;
    case ROUTES.professional:
      return `Painel profissional · ${APP_NAME}`;
    case ROUTES.professionalStudents:
      return `Alunos · Profissional · ${APP_NAME}`;
    case ROUTES.professionalWorkoutPlans:
      return `Fichas · Profissional · ${APP_NAME}`;
    case ROUTES.professionalExercises:
      return `Exercícios · Profissional · ${APP_NAME}`;
    case ROUTES.professionalAssessments:
      return `Avaliações · Profissional · ${APP_NAME}`;
    case ROUTES.professionalExerciseRequests:
      return `Solicitações · Profissional · ${APP_NAME}`;
    case ROUTES.student:
      return `Início · ${APP_NAME}`;
    case ROUTES.studentWorkoutPlan:
      return `Ficha atual · ${APP_NAME}`;
    case ROUTES.studentHistory:
      return `Histórico · ${APP_NAME}`;
    case ROUTES.studentFrequency:
      return `Frequência · ${APP_NAME}`;
    case ROUTES.studentAssessments:
      return `Avaliações físicas · ${APP_NAME}`;
    case ROUTES.studentNotifications:
      return `Notificações · ${APP_NAME}`;
    case ROUTES.studentReminders:
      return `Lembretes · ${APP_NAME}`;
    case ROUTES.studentExerciseRequests:
      return `Solicitações de exercício · ${APP_NAME}`;
    default:
      if (normalized.startsWith(STUDENT_WORKOUT_DAY_PREFIX)) {
        return `Treino · ${APP_NAME}`;
      }
      if (normalized.startsWith(STUDENT_SESSION_PREFIX)) {
        return `Sessão de treino · ${APP_NAME}`;
      }
      return APP_NAME;
  }
}

/**
 * Sincroniza `document.title` com a rota ativa e anuncia navegações
 * client-side via região `aria-live` para leitores de tela (UX-07, WCAG 2.4.2).
 */
export function RouteTitleUpdater() {
  const { pathname } = useLocation();
  const [announcement, setAnnouncement] = useState('');
  const hasMountedRef = useRef(false);

  useEffect(() => {
    const title = resolveDocumentTitle(pathname);
    document.title = title;
    if (hasMountedRef.current) {
      setAnnouncement(title);
    } else {
      hasMountedRef.current = true;
    }
  }, [pathname]);

  return (
    <div
      data-route-announcer="true"
      aria-live="polite"
      aria-atomic="true"
      className="sr-only"
    >
      {announcement}
    </div>
  );
}
