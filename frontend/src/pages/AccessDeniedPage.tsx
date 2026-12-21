import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.tsx';
import { getDefaultRouteForUser, ROUTES } from '../auth/authorization.ts';
import { SessionLoadingScreen } from '../components/SessionLoadingScreen.tsx';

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
    <main className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12 text-slate-900">
      <section className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">
          Acesso negado
        </h1>
        <p className="mt-3 text-sm text-slate-600">
          Seu perfil atual não possui permissão para acessar esta área.
        </p>

        <div className="mt-6 flex flex-wrap gap-3">
          {!user && (
            <Link
              to={ROUTES.login}
              className="rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none"
            >
              Ir para login
            </Link>
          )}
          {hasDifferentHome && (
            <Link
              to={homeRoute}
              className="rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none"
            >
              Ir para minha área
            </Link>
          )}
          {user && (
            <button
              type="button"
              onClick={handleLogout}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-semibold text-slate-700 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/30 focus:outline-none"
            >
              Sair
            </button>
          )}
        </div>
      </section>
    </main>
  );
}
