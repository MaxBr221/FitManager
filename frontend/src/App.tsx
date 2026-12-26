import { lazy, Suspense } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth/AuthContext.tsx';
import { getDefaultRouteForUser, ROUTES } from './auth/authorization.ts';
import { AdminLayout } from './components/layouts/AdminLayout.tsx';
import { ProfessionalLayout } from './components/layouts/ProfessionalLayout.tsx';
import { StudentLayout } from './components/layouts/StudentLayout.tsx';
import { ProtectedRoute } from './components/ProtectedRoute.tsx';
import { RouteTitleUpdater } from './components/RouteTitleUpdater.tsx';
import { SessionLoadingScreen } from './components/SessionLoadingScreen.tsx';
import { AccessDeniedPage } from './pages/AccessDeniedPage.tsx';
import { LoginPage } from './pages/LoginPage.tsx';

// Code-splitting por área (custo $0, menor bundle inicial no celular)
const AdminWorkspacePage = lazy(() =>
  import('./pages/AdminWorkspacePage.tsx').then((m) => ({ default: m.AdminWorkspacePage })),
);
const AdminAcademiesPage = lazy(() =>
  import('./pages/AdminAcademiesPage.tsx').then((m) => ({ default: m.AdminAcademiesPage })),
);
const AdminPlansPage = lazy(() =>
  import('./pages/AdminPlansPage.tsx').then((m) => ({ default: m.AdminPlansPage })),
);
const AdminSubscriptionsPage = lazy(() =>
  import('./pages/AdminSubscriptionsPage.tsx').then((m) => ({
    default: m.AdminSubscriptionsPage,
  })),
);
const AdminExercisesPage = lazy(() =>
  import('./pages/AdminExercisesPage.tsx').then((m) => ({ default: m.AdminExercisesPage })),
);
const AdminUsersAuditPage = lazy(() =>
  import('./pages/AdminUsersAuditPage.tsx').then((m) => ({ default: m.AdminUsersAuditPage })),
);

const ProfessionalWorkspacePage = lazy(() =>
  import('./pages/ProfessionalWorkspacePage.tsx').then((m) => ({
    default: m.ProfessionalWorkspacePage,
  })),
);
const ProfessionalStudentsPage = lazy(() =>
  import('./pages/ProfessionalStudentsPage.tsx').then((m) => ({
    default: m.ProfessionalStudentsPage,
  })),
);
const ProfessionalWorkoutPlansPage = lazy(() =>
  import('./pages/ProfessionalWorkoutPlansPage.tsx').then((m) => ({
    default: m.ProfessionalWorkoutPlansPage,
  })),
);
const ProfessionalExercisesPage = lazy(() =>
  import('./pages/ProfessionalExercisesPage.tsx').then((m) => ({
    default: m.ProfessionalExercisesPage,
  })),
);
const ProfessionalAssessmentsPage = lazy(() =>
  import('./pages/ProfessionalAssessmentsPage.tsx').then((m) => ({
    default: m.ProfessionalAssessmentsPage,
  })),
);
const ProfessionalExerciseRequestsPage = lazy(() =>
  import('./pages/ProfessionalExerciseRequestsPage.tsx').then((m) => ({
    default: m.ProfessionalExerciseRequestsPage,
  })),
);

const StudentHomePage = lazy(() =>
  import('./pages/StudentHomePage.tsx').then((m) => ({ default: m.StudentHomePage })),
);
const StudentWorkoutPlanPage = lazy(() =>
  import('./pages/StudentWorkoutPlanPage.tsx').then((m) => ({
    default: m.StudentWorkoutPlanPage,
  })),
);
const StudentWorkoutDayPage = lazy(() =>
  import('./pages/StudentWorkoutDayPage.tsx').then((m) => ({
    default: m.StudentWorkoutDayPage,
  })),
);
const StudentSessionPage = lazy(() =>
  import('./pages/StudentSessionPage.tsx').then((m) => ({ default: m.StudentSessionPage })),
);
const StudentHistoryPage = lazy(() =>
  import('./pages/StudentHistoryPage.tsx').then((m) => ({ default: m.StudentHistoryPage })),
);
const StudentFrequencyPage = lazy(() =>
  import('./pages/StudentFrequencyPage.tsx').then((m) => ({
    default: m.StudentFrequencyPage,
  })),
);
const StudentAssessmentsPage = lazy(() =>
  import('./pages/StudentAssessmentsPage.tsx').then((m) => ({
    default: m.StudentAssessmentsPage,
  })),
);
const StudentNotificationsPage = lazy(() =>
  import('./pages/StudentNotificationsPage.tsx').then((m) => ({
    default: m.StudentNotificationsPage,
  })),
);
const StudentRemindersPage = lazy(() =>
  import('./pages/StudentRemindersPage.tsx').then((m) => ({
    default: m.StudentRemindersPage,
  })),
);
const StudentExerciseRequestsPage = lazy(() =>
  import('./pages/StudentExerciseRequestsPage.tsx').then((m) => ({
    default: m.StudentExerciseRequestsPage,
  })),
);

function RootRedirect() {
  const { status, user } = useAuth();

  if (status === 'loading') {
    return <SessionLoadingScreen />;
  }

  if (status === 'authenticated' && user) {
    return <Navigate to={getDefaultRouteForUser(user)} replace />;
  }

  return <Navigate to={ROUTES.login} replace />;
}

export function AppRoutes() {
  return (
    <>
      <RouteTitleUpdater />
      <Suspense fallback={<SessionLoadingScreen />}>
        <Routes>
          <Route path={ROUTES.root} element={<RootRedirect />} />
          <Route path={ROUTES.login} element={<LoginPage />} />
          <Route path={ROUTES.accessDenied} element={<AccessDeniedPage />} />

          <Route
            element={
              <ProtectedRoute requirement={{ kind: 'platformAdmin' }}>
                <AdminLayout />
              </ProtectedRoute>
            }
          >
            <Route path={ROUTES.admin} element={<AdminWorkspacePage />} />
            <Route path={ROUTES.adminAcademies} element={<AdminAcademiesPage />} />
            <Route path={ROUTES.adminPlans} element={<AdminPlansPage />} />
            <Route path={ROUTES.adminSubscriptions} element={<AdminSubscriptionsPage />} />
            <Route path={ROUTES.adminExercises} element={<AdminExercisesPage />} />
            <Route path={ROUTES.adminUsersAudit} element={<AdminUsersAuditPage />} />
          </Route>

          <Route
            element={
              <ProtectedRoute requirement={{ kind: 'role', role: 'PROFESSIONAL' }}>
                <ProfessionalLayout />
              </ProtectedRoute>
            }
          >
            <Route path={ROUTES.professional} element={<ProfessionalWorkspacePage />} />
            <Route
              path={ROUTES.professionalStudents}
              element={<ProfessionalStudentsPage />}
            />
            <Route
              path={ROUTES.professionalWorkoutPlans}
              element={<ProfessionalWorkoutPlansPage />}
            />
            <Route
              path={ROUTES.professionalExercises}
              element={<ProfessionalExercisesPage />}
            />
            <Route
              path={ROUTES.professionalAssessments}
              element={<ProfessionalAssessmentsPage />}
            />
            <Route
              path={ROUTES.professionalExerciseRequests}
              element={<ProfessionalExerciseRequestsPage />}
            />
          </Route>

          <Route
            element={
              <ProtectedRoute requirement={{ kind: 'role', role: 'STUDENT' }}>
                <StudentLayout />
              </ProtectedRoute>
            }
          >
            <Route path={ROUTES.student} element={<StudentHomePage />} />
            <Route path={ROUTES.studentWorkoutPlan} element={<StudentWorkoutPlanPage />} />
            <Route path={ROUTES.studentWorkoutDay} element={<StudentWorkoutDayPage />} />
            <Route path={ROUTES.studentSession} element={<StudentSessionPage />} />
            <Route path={ROUTES.studentHistory} element={<StudentHistoryPage />} />
            <Route path={ROUTES.studentFrequency} element={<StudentFrequencyPage />} />
            <Route path={ROUTES.studentAssessments} element={<StudentAssessmentsPage />} />
            <Route path={ROUTES.studentNotifications} element={<StudentNotificationsPage />} />
            <Route path={ROUTES.studentReminders} element={<StudentRemindersPage />} />
            <Route
              path={ROUTES.studentExerciseRequests}
              element={<StudentExerciseRequestsPage />}
            />
          </Route>

          <Route path="*" element={<Navigate to={ROUTES.root} replace />} />
        </Routes>
      </Suspense>
    </>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </BrowserRouter>
  );
}
