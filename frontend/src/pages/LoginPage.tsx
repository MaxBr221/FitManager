import { useState, type FormEvent } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { ApiError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import {
  getDefaultRouteForUser,
  resolveSafeRedirectPath,
} from '../auth/authorization.ts';
import { SessionLoadingScreen } from '../components/SessionLoadingScreen.tsx';

function extractRedirectFromState(state: unknown): unknown {
  if (!state || typeof state !== 'object') {
    return null;
  }
  return (state as Record<string, unknown>).from ?? null;
}

export function LoginPage() {
  const { status, user, login } = useAuth();
  const location = useLocation();
  const fromState = extractRedirectFromState(location.state);

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  if (status === 'loading') {
    return <SessionLoadingScreen />;
  }

  if (status === 'authenticated' && user) {
    const target = resolveSafeRedirectPath(
      fromState,
      getDefaultRouteForUser(user),
    );
    return <Navigate to={target} replace />;
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setErrorMessage(null);

    if (!email.trim() || !password) {
      setErrorMessage('Informe e-mail e senha para entrar.');
      return;
    }

    setIsSubmitting(true);
    try {
      await login(email, password);
    } catch (error: unknown) {
      if (error instanceof ApiError) {
        setErrorMessage(error.message);
      } else {
        setErrorMessage('Não foi possível entrar. Tente novamente.');
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  const errorId = errorMessage ? 'login-error' : undefined;

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12 text-slate-900">
      <section className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
        <header className="mb-6">
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            FitManager
          </h1>
          <p className="mt-2 text-sm text-slate-600">
            Entre com sua conta para acessar sua área de treinos.
          </p>
        </header>

        <form className="space-y-4" onSubmit={handleSubmit} noValidate>
          <div>
            <label
              htmlFor="login-email"
              className="block text-sm font-medium text-slate-700"
            >
              E-mail
            </label>
            <input
              id="login-email"
              name="email"
              type="email"
              autoComplete="email"
              aria-required="true"
              aria-invalid={Boolean(errorMessage)}
              aria-describedby={errorId}
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              disabled={isSubmitting}
              className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none disabled:bg-slate-100"
              placeholder="voce@academia.com"
            />
          </div>

          <div>
            <label
              htmlFor="login-password"
              className="block text-sm font-medium text-slate-700"
            >
              Senha
            </label>
            <input
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              aria-required="true"
              aria-invalid={Boolean(errorMessage)}
              aria-describedby={errorId}
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              disabled={isSubmitting}
              className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-slate-900 focus:ring-2 focus:ring-slate-900/20 focus:outline-none disabled:bg-slate-100"
              placeholder="••••••••"
            />
          </div>

          {errorMessage && (
            <p
              id="login-error"
              role="alert"
              className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700"
            >
              {errorMessage}
            </p>
          )}

          <button
            type="submit"
            disabled={isSubmitting}
            className="w-full rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-slate-800 focus:ring-2 focus:ring-slate-900/30 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60"
          >
            {isSubmitting ? 'Entrando...' : 'Entrar'}
          </button>
        </form>
      </section>
    </main>
  );
}
