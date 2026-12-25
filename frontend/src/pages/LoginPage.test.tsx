import { fireEvent, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { renderWithUser } from '../test/render.tsx';
import { LoginPage } from './LoginPage.tsx';

function renderLogin() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/login']}>
      <AuthProvider>
        <LoginPage />
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('LoginPage validation and ProblemDetail mapping (UX-04)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('validates single missing field, invalid email format, and email length > 254', async () => {
    const { user } = renderLogin();
    const emailInput = screen.getByLabelText(/e-mail/i);
    const passwordInput = screen.getByLabelText(/senha/i);
    const submitBtn = screen.getByRole('button', { name: /entrar/i });

    await user.type(emailInput, 'ana@fit.com');
    await user.click(submitBtn);
    expect(screen.getByRole('alert')).toHaveTextContent('Informe sua senha.');
    expect(passwordInput).toHaveAttribute('aria-invalid', 'true');
    expect(passwordInput).toHaveFocus();
    expect(emailInput).toHaveAttribute('aria-invalid', 'false');

    await user.type(passwordInput, 'StrongPass!1');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();

    await user.clear(emailInput);
    await user.type(emailInput, 'email-invalido');
    await user.click(submitBtn);
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Informe um endereço de e-mail válido.',
    );
    expect(emailInput).toHaveFocus();

    fireEvent.change(emailInput, {
      target: { value: `${'a'.repeat(245)}@example.com` },
    });
    await user.click(submitBtn);
    expect(screen.getByRole('alert')).toHaveTextContent(/máximo 254 caracteres/i);
  });

  it('maps 400 ProblemDetail error strictly to the affected field and clears on edit', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 400,
          detail: 'Um ou mais campos estão inválidos.',
          errors: [{ field: 'email', message: 'Formato rejeitado pelo servidor.' }],
        }),
        { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );

    const { user } = renderLogin();
    const emailInput = screen.getByLabelText(/e-mail/i);
    const passwordInput = screen.getByLabelText(/senha/i);

    await user.type(emailInput, 'ana@fit.com');
    await user.type(passwordInput, 'StrongPass!1');
    await user.click(screen.getByRole('button', { name: /entrar/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Formato rejeitado pelo servidor.',
    );
    expect(emailInput).toHaveAttribute('aria-invalid', 'true');
    expect(passwordInput).toHaveAttribute('aria-invalid', 'false');
    expect(emailInput).toHaveFocus();

    await user.type(emailInput, 'x');
    expect(emailInput).toHaveAttribute('aria-invalid', 'false');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('preserves unmapped global ProblemDetail errors in FormAlert', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 400,
          detail: 'Erro de validação',
          errors: [
            { field: 'loginRequest', message: 'Credenciais inconsistentes.' },
          ],
        }),
        { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );

    const { user } = renderLogin();
    await user.type(screen.getByLabelText(/e-mail/i), 'ana@fit.com');
    await user.type(screen.getByLabelText(/senha/i), 'StrongPass!1');
    await user.click(screen.getByRole('button', { name: /entrar/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Credenciais inconsistentes.',
    );
  });
});
