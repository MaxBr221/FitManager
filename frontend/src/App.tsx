import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth/AuthContext.tsx';
import { getDefaultRouteForUser, ROUTES } from './auth/authorization.ts';
import { ProtectedRoute } from './components/ProtectedRoute.tsx';
import { SessionLoadingScreen } from './components/SessionLoadingScreen.tsx';
import { AccessDeniedPage } from './pages/AccessDeniedPage.tsx';
import { LoginPage } from './pages/LoginPage.tsx';
import { RoleWorkspacePage } from './pages/RoleWorkspacePage.tsx';
import { StudentFrequencyPage } from './pages/StudentFrequencyPage.tsx';
import { StudentHistoryPage } from './pages/StudentHistoryPage.tsx';
import { StudentHomePage } from './pages/StudentHomePage.tsx';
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
    <Routes>
      <Route path={ROUTES.root} element={<RootRedirect />} />
      <Route path={ROUTES.login} element={<LoginPage />} />
      <Route path={ROUTES.accessDenied} element={<AccessDeniedPage />} />

      <Route
        path={ROUTES.admin}
        element={
          <ProtectedRoute requirement={{ kind: 'platformAdmin' }}>
            <RoleWorkspacePage
              title="Administração da Plataforma"
              description="Gestão global de academias e biblioteca padrão."
              roleLabel="Administrador da Plataforma"
            />
          </ProtectedRoute>
        }
      />

      <Route
        path={ROUTES.professional}
        element={
          <ProtectedRoute
            requirement={{ kind: 'role', role: 'PROFESSIONAL' }}
          >
            <RoleWorkspacePage
              title="Área do Profissional"
              description="Painel operacional para acompanhar alunos, fichas e treinos."
              roleLabel="Profissional"
              roleFilter="PROFESSIONAL"
            />
          </ProtectedRoute>
        }
      />

      <Route
        path={ROUTES.student}
        element={
          <ProtectedRoute requirement={{ kind: 'role', role: 'STUDENT' }}>
            <StudentHomePage />
          </ProtectedRoute>
        }
      />

      <Route
        path={ROUTES.studentWorkoutPlan}
        element={
          <ProtectedRoute requirement={{ kind: 'role', role: 'STUDENT' }}>
            <StudentWorkoutPlanPage />
          </ProtectedRoute>
        }
      />

      <Route
        path={ROUTES.studentWorkoutDay}
        element={
          <ProtectedRoute requirement={{ kind: 'role', role: 'STUDENT' }}>
            <StudentWorkoutDayPage />
          </ProtectedRoute>
        }
      />

      <Route
        path={ROUTES.studentSession}
        element={
          <ProtectedRoute requirement={{ kind: 'role', role: 'STUDENT' }}>
            <StudentSessionPage />
          </ProtectedRoute>
        }
      />

      <Route
        path={ROUTES.studentHistory}
        element={
          <ProtectedRoute requirement={{ kind: 'role', role: 'STUDENT' }}>
            <StudentHistoryPage />
          </ProtectedRoute>
        }
      />

      <Route
        path={ROUTES.studentFrequency}
        element={
          <ProtectedRoute requirement={{ kind: 'role', role: 'STUDENT' }}>
            <StudentFrequencyPage />
          </ProtectedRoute>
        }
      />

      <Route path="*" element={<Navigate to={ROUTES.root} replace />} />
    </Routes>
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
