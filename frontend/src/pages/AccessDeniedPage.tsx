import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.tsx';
import { getDefaultRouteForUser, ROUTES } from '../auth/authorization.ts';
import { BrandLogo } from '../components/BrandLogo.tsx';
import { SessionLoadingScreen } from '../components/SessionLoadingScreen.tsx';
import { Button, buttonClasses } from '../components/ui/Button.tsx';

export function AccessDeniedPage() {
  const { status, user, logout } = useAuth();
  const navigate = useNavigate();

  if (status === 'loading') {
    return <SessionLoadingScreen />;
  }

  const homeRoute = user ? getDefaultRouteForUser(user) : ROUTES.login;
  const hasDifferentHome = Boolean(user && homeRoute !== ROUTES.accessDenied);

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  return (
    <main
      id="main-content"
      tabIndex={-1}
      className="flex min-h-screen items-center justify-center bg-canvas px-4 py-12 text-ink"
    >
      <section className="w-full max-w-md rounded-2xl border border-border-default bg-surface p-6 shadow-sm sm:p-8">
        <BrandLogo size="sm" showWordmark className="mb-5" />
        <h1 className="text-2xl font-bold tracking-tight text-ink">
          Acesso negado
        </h1>
        <p className="mt-3 text-sm text-ink-muted">
          Seu perfil atual não possui permissão para acessar esta área.
        </p>

        <div className="mt-6 flex flex-wrap gap-3">
          {!user && (
            <Link to={ROUTES.login} className={buttonClasses('primary', 'md')}>
              Ir para login
            </Link>
          )}
          {hasDifferentHome && (
            <Link to={homeRoute} className={buttonClasses('primary', 'md')}>
              Ir para minha área
            </Link>
          )}
          {user && (
            <Button variant="secondary" onClick={handleLogout}>
              Sair
            </Button>
          )}
        </div>
      </section>
    </main>
  );
}
