import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.tsx';
import { meetsRequirement, ROUTES } from '../auth/authorization.ts';
import type { RouteRequirement } from '../auth/types.ts';
import { SessionLoadingScreen } from './SessionLoadingScreen.tsx';

interface ProtectedRouteProps {
  requirement?: RouteRequirement;
  children: ReactNode;
}

/**
 * Proteção declarativa de UX para rotas privadas. A autorização real é sempre validada no backend (SEG-01).
 */
export function ProtectedRoute({ requirement, children }: ProtectedRouteProps) {
  const { status, user } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return <SessionLoadingScreen />;
  }

  if (status === 'unauthenticated' || !user) {
    const from = `${location.pathname}${location.search}${location.hash}`;
    return <Navigate to={ROUTES.login} state={{ from }} replace />;
  }

  if (requirement && !meetsRequirement(user, requirement)) {
    return <Navigate to={ROUTES.accessDenied} replace />;
  }

  return <>{children}</>;
}
