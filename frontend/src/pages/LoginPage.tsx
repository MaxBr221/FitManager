import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { ApiError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import {
  getDefaultRouteForUser,
  resolveSafeRedirectPath,
} from '../auth/authorization.ts';
import { BrandLogo } from '../components/BrandLogo.tsx';
import { SessionLoadingScreen } from '../components/SessionLoadingScreen.tsx';
import { Button } from '../components/ui/Button.tsx';
import { FormAlert } from '../components/ui/FormAlert.tsx';
import { FormField, inputClasses } from '../components/ui/FormField.tsx';
import {
  extractFieldErrors,
  isValidEmail,
} from '../components/ui/formValidation.ts';

const MAX_EMAIL_LENGTH = 254;
const KNOWN_FIELDS = new Set(['email', 'password']);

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
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [isSubmitting, setIsSubmitting] = useState(false);

  const emailRef = useRef<HTMLInputElement | null>(null);
  const passwordRef = useRef<HTMLInputElement | null>(null);
  const pendingFocusRef = useRef<'email' | 'password' | null>(null);

  useEffect(() => {
    if (isSubmitting || !pendingFocusRef.current) {
      return;
    }
    const target = pendingFocusRef.current;
    pendingFocusRef.current = null;
    if (target === 'email') {
      emailRef.current?.focus();
    } else {
      passwordRef.current?.focus();
    }
  }, [isSubmitting, fieldErrors, errorMessage]);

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

  function clearFieldError(field: 'email' | 'password') {
    setErrorMessage(null);
    setFieldErrors((current) => {
      if (!(field in current)) {
        return current;
      }
      const next = { ...current };
      delete next[field];
      return next;
    });
  }

  function focusFirstInvalid(errors: Record<string, string>) {
    if (errors.email) {
      pendingFocusRef.current = 'email';
      emailRef.current?.focus();
    } else if (errors.password) {
      pendingFocusRef.current = 'password';
      passwordRef.current?.focus();
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setErrorMessage(null);
    setFieldErrors({});

    const trimmedEmail = email.trim();
    if (!trimmedEmail && !password) {
      setErrorMessage('Informe e-mail e senha para entrar.');
      emailRef.current?.focus();
      return;
    }

    const nextErrors: Record<string, string> = {};
    if (!trimmedEmail) {
      nextErrors.email = 'Informe seu e-mail.';
    } else if (trimmedEmail.length > MAX_EMAIL_LENGTH) {
      nextErrors.email = `O e-mail deve ter no máximo ${MAX_EMAIL_LENGTH} caracteres.`;
    } else if (!isValidEmail(trimmedEmail)) {
      nextErrors.email = 'Informe um endereço de e-mail válido.';
    }
    if (!password) {
      nextErrors.password = 'Informe sua senha.';
    }

    if (Object.keys(nextErrors).length > 0) {
      setFieldErrors(nextErrors);
      focusFirstInvalid(nextErrors);
      return;
    }

    setIsSubmitting(true);
    try {
      await login(trimmedEmail, password);
    } catch (error: unknown) {
      const serverFieldErrors = extractFieldErrors(error);
      const knownErrors: Record<string, string> = {};
      const unmappedMessages: string[] = [];

      for (const [field, message] of Object.entries(serverFieldErrors)) {
        if (KNOWN_FIELDS.has(field)) {
          knownErrors[field] = message;
        } else {
          unmappedMessages.push(message);
        }
      }

      if (Object.keys(knownErrors).length > 0) {
        setFieldErrors(knownErrors);
        focusFirstInvalid(knownErrors);
        if (unmappedMessages.length > 0) {
          setErrorMessage(unmappedMessages.join(' '));
        }
      } else if (unmappedMessages.length > 0) {
        setErrorMessage(unmappedMessages.join(' '));
      } else if (error instanceof ApiError) {
        setErrorMessage(error.message);
      } else {
        setErrorMessage('Não foi possível entrar. Tente novamente.');
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  const hasKnownFieldErrors = Boolean(fieldErrors.email || fieldErrors.password);
  const formErrorId = errorMessage ? 'login-error' : undefined;
  const emailHasError = Boolean(
    fieldErrors.email || (!hasKnownFieldErrors && errorMessage),
  );
  const passwordHasError = Boolean(
    fieldErrors.password || (!hasKnownFieldErrors && errorMessage),
  );

  return (
    <main
      id="main-content"
      tabIndex={-1}
      className="flex min-h-screen items-center justify-center bg-canvas px-4 py-12 text-ink"
    >
      <section className="w-full max-w-md rounded-2xl border border-border-default bg-surface p-6 shadow-sm sm:p-8">
        <header className="mb-6">
          <div className="flex items-center gap-3">
            <BrandLogo size="md" />
            <h1 className="text-2xl font-bold tracking-tight text-ink">
              FitManager
            </h1>
          </div>
          <p className="mt-3 text-sm text-ink-muted">
            Entre com sua conta para acessar sua área de treinos.
          </p>
        </header>

        <form className="space-y-4" onSubmit={handleSubmit} noValidate>
          <FormField
            id="login-email"
            label="E-mail"
            error={fieldErrors.email}
            required
          >
            <input
              ref={emailRef}
              id="login-email"
              name="email"
              type="email"
              autoComplete="email"
              aria-required="true"
              aria-invalid={emailHasError}
              aria-describedby={
                fieldErrors.email
                  ? 'login-email-error'
                  : !hasKnownFieldErrors
                    ? formErrorId
                    : undefined
              }
              value={email}
              onChange={(event) => {
                setEmail(event.target.value);
                clearFieldError('email');
              }}
              disabled={isSubmitting}
              className={inputClasses(emailHasError)}
              placeholder="voce@academia.com"
            />
          </FormField>

          <FormField
            id="login-password"
            label="Senha"
            error={fieldErrors.password}
            required
          >
            <input
              ref={passwordRef}
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              aria-required="true"
              aria-invalid={passwordHasError}
              aria-describedby={
                fieldErrors.password
                  ? 'login-password-error'
                  : !hasKnownFieldErrors
                    ? formErrorId
                    : undefined
              }
              value={password}
              onChange={(event) => {
                setPassword(event.target.value);
                clearFieldError('password');
              }}
              disabled={isSubmitting}
              className={inputClasses(passwordHasError)}
              placeholder="••••••••"
            />
          </FormField>

          {errorMessage && (
            <FormAlert id="login-error" variant="error">
              {errorMessage}
            </FormAlert>
          )}

          <Button type="submit" fullWidth disabled={isSubmitting}>
            {isSubmitting ? 'Entrando...' : 'Entrar'}
          </Button>
        </form>
      </section>
    </main>
  );
}
