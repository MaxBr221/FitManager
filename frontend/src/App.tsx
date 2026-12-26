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
import { AdminAcademiesPage } from './pages/AdminAcademiesPage.tsx';
import { AdminExercisesPage } from './pages/AdminExercisesPage.tsx';
import { AdminPlansPage } from './pages/AdminPlansPage.tsx';
import { AdminSubscriptionsPage } from './pages/AdminSubscriptionsPage.tsx';
import { AdminUsersAuditPage } from './pages/AdminUsersAuditPage.tsx';
import { AdminWorkspacePage } from './pages/AdminWorkspacePage.tsx';
import { LoginPage } from './pages/LoginPage.tsx';
import { ProfessionalExerciseRequestsPage } from './pages/ProfessionalExerciseRequestsPage.tsx';
import { ProfessionalExercisesPage } from './pages/ProfessionalExercisesPage.tsx';
import { ProfessionalStudentsPage } from './pages/ProfessionalStudentsPage.tsx';
import { ProfessionalWorkoutPlansPage } from './pages/ProfessionalWorkoutPlansPage.tsx';
import { ProfessionalWorkspacePage } from './pages/ProfessionalWorkspacePage.tsx';
import { StudentAssessmentsPage } from './pages/StudentAssessmentsPage.tsx';
import { StudentExerciseRequestsPage } from './pages/StudentExerciseRequestsPage.tsx';
import { StudentFrequencyPage } from './pages/StudentFrequencyPage.tsx';
import { StudentHistoryPage } from './pages/StudentHistoryPage.tsx';
import { StudentHomePage } from './pages/StudentHomePage.tsx';
import { StudentNotificationsPage } from './pages/StudentNotificationsPage.tsx';
import { StudentRemindersPage } from './pages/StudentRemindersPage.tsx';
import { StudentSessionPage } from './pages/StudentSessionPage.tsx';
import { StudentWorkoutDayPage } from './pages/StudentWorkoutDayPage.tsx';
import { StudentWorkoutPlanPage } from './pages/StudentWorkoutPlanPage.tsx';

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
          <Route
            path={ROUTES.adminAcademies}
            element={<AdminAcademiesPage />}
          />
          <Route path={ROUTES.adminPlans} element={<AdminPlansPage />} />
          <Route
            path={ROUTES.adminSubscriptions}
            element={<AdminSubscriptionsPage />}
          />
          <Route
            path={ROUTES.adminExercises}
            element={<AdminExercisesPage />}
          />
          <Route
            path={ROUTES.adminUsersAudit}
            element={<AdminUsersAuditPage />}
          />
        </Route>

        <Route
          element={
            <ProtectedRoute requirement={{ kind: 'role', role: 'PROFESSIONAL' }}>
              <ProfessionalLayout />
            </ProtectedRoute>
          }
        >
          <Route
            path={ROUTES.professional}
            element={<ProfessionalWorkspacePage />}
          />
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
          <Route
            path={ROUTES.studentWorkoutPlan}
            element={<StudentWorkoutPlanPage />}
          />
          <Route
            path={ROUTES.studentWorkoutDay}
            element={<StudentWorkoutDayPage />}
          />
          <Route
            path={ROUTES.studentSession}
            element={<StudentSessionPage />}
          />
          <Route
            path={ROUTES.studentHistory}
            element={<StudentHistoryPage />}
          />
          <Route
            path={ROUTES.studentFrequency}
            element={<StudentFrequencyPage />}
          />
          <Route
            path={ROUTES.studentAssessments}
            element={<StudentAssessmentsPage />}
          />
          <Route
            path={ROUTES.studentNotifications}
            element={<StudentNotificationsPage />}
          />
          <Route
            path={ROUTES.studentReminders}
            element={<StudentRemindersPage />}
          />
          <Route
            path={ROUTES.studentExerciseRequests}
            element={<StudentExerciseRequestsPage />}
          />
        </Route>

        <Route path="*" element={<Navigate to={ROUTES.root} replace />} />
      </Routes>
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
