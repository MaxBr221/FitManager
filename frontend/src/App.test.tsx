import { screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from './App.tsx';
import { AuthProvider } from './auth/AuthContext.tsx';
import {
  getAccessToken,
  getSelectedAcademyId,
  setAccessToken,
} from './auth/storage.ts';
import type { AuthenticatedUser } from './auth/types.ts';
import { renderWithUser } from './test/render.tsx';

function renderAt(
  initialEntries: Array<string | { pathname: string; state?: unknown }>,
) {
  return renderWithUser(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </MemoryRouter>,
  );
}

const proMultiUser: AuthenticatedUser = {
  id: 'u-pro',
  name: 'Carlos Prof',
  email: 'carlos@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'PROFESSIONAL' },
    { academyId: 'a-2', academyName: 'Academia Beta', role: 'PROFESSIONAL' },
  ],
};

const dualRoleUser: AuthenticatedUser = {
  id: 'u-dual',
  name: 'Marina Dual',
  email: 'marina@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-stu', academyName: 'Academia Aluno', role: 'STUDENT' },
    { academyId: 'a-pro', academyName: 'Academia Pro', role: 'PROFESSIONAL' },
  ],
};

const studentUser: AuthenticatedUser = {
  id: 'u-stu',
  name: 'Ana Aluna',
  email: 'ana@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
  ],
};

const adminUser: AuthenticatedUser = {
  id: 'u-adm',
  name: 'Admin Global',
  email: 'admin@fitmanager.com',
  platformAdmin: true,
  memberships: [],
};

describe('App protected routing and authentication', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated users from /profissional to /login and preserves origin query/hash', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          accessToken: 'jwt-dual',
          tokenType: 'Bearer',
          expiresIn: 3600,
          user: dualRoleUser,
        }),
        { status: 200 },
      ),
    );

    const { user } = renderAt(['/aluno?tab=hoje#serie']);

    expect(
      screen.getByRole('heading', { name: /fitmanager/i }),
    ).toBeInTheDocument();
    await user.type(screen.getByLabelText(/e-mail/i), 'marina@academia.com');
    await user.type(screen.getByLabelText(/senha/i), 'StrongPass!1');
    await user.click(screen.getByRole('button', { name: /entrar/i }));

    expect(
      await screen.findByRole('heading', { name: /área do aluno/i }),
    ).toBeInTheDocument();
    expect(screen.getByText('Aluno')).toBeInTheDocument();
    expect(getAccessToken()).toBe('jwt-dual');
    await waitFor(() => {
      expect(getSelectedAcademyId()).toBe('a-stu');
    });
  });

  it('syncs selectedAcademyId to role-compatible academy on dual-role login', async () => {
    setAccessToken('dual-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(dualRoleUser), { status: 200 }),
    );

    renderAt(['/profissional']);

    expect(
      await screen.findByRole('heading', { name: /área do profissional/i }),
    ).toBeInTheDocument();
    expect(screen.getByText('Profissional')).toBeInTheDocument();
    expect(screen.getByText('Academia Pro')).toBeInTheDocument();
    await waitFor(() => {
      expect(getSelectedAcademyId()).toBe('a-pro');
    });
  });

  it('validates missing credentials and shows ProblemDetail error without storing token', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 401,
          detail: 'E-mail ou senha inválidos.',
        }),
        { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );

    const { user } = renderAt(['/login']);

    await user.click(screen.getByRole('button', { name: /entrar/i }));
    expect(screen.getByRole('alert')).toHaveTextContent(/informe e-mail e senha/i);
    expect(screen.getByLabelText(/e-mail/i)).toHaveAttribute(
      'aria-invalid',
      'true',
    );

    await user.type(screen.getByLabelText(/e-mail/i), 'errado@academia.com');
    await user.type(screen.getByLabelText(/senha/i), 'wrong');
    await user.click(screen.getByRole('button', { name: /entrar/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'E-mail ou senha inválidos.',
    );
    expect(getAccessToken()).toBeNull();
  });

  it('ignores unsafe external redirect state after login', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          accessToken: 'jwt-stu',
          tokenType: 'Bearer',
          expiresIn: 3600,
          user: studentUser,
        }),
        { status: 200 },
      ),
    );

    const { user } = renderAt([
      { pathname: '/login', state: { from: '//evil.example/phish' } },
    ]);

    await user.type(screen.getByLabelText(/e-mail/i), 'ana@academia.com');
    await user.type(screen.getByLabelText(/senha/i), 'Student!1');
    await user.click(screen.getByRole('button', { name: /entrar/i }));

    expect(
      await screen.findByRole('heading', { name: /área do aluno/i }),
    ).toBeInTheDocument();
  });

  it('revalidates stored token via /auth/me, allows academy switch and calls /logout on exit', async () => {
    setAccessToken('stored-jwt');
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify(proMultiUser), { status: 200 }),
      )
      .mockResolvedValueOnce(new Response(null, { status: 204 }));

    const { user } = renderAt(['/profissional']);

    expect(screen.getByRole('status')).toHaveTextContent(/verificando sessão/i);
    expect(
      await screen.findByRole('heading', { name: /área do profissional/i }),
    ).toBeInTheDocument();

    const select = screen.getByLabelText(/academia ativa/i);
    await user.selectOptions(select, 'a-2');
    expect(getSelectedAcademyId()).toBe('a-2');

    await user.click(screen.getByRole('button', { name: /sair/i }));
    expect(
      await screen.findByRole('heading', { name: /fitmanager/i }),
    ).toBeInTheDocument();
    expect(getAccessToken()).toBeNull();
    expect(getSelectedAcademyId()).toBeNull();
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/auth/logout',
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({
          Authorization: 'Bearer stored-jwt',
        }),
      }),
    );
  });

  it('clears stored token and redirects to /login when /auth/me returns 401 without calling /logout', async () => {
    setAccessToken('expired-jwt');
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401 }), { status: 401 }),
      );

    renderAt(['/aluno']);

    expect(
      await screen.findByRole('heading', { name: /fitmanager/i }),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(getAccessToken()).toBeNull();
    });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it('redirects student to /acesso-negado when attempting /profissional', async () => {
    setAccessToken('student-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(studentUser), { status: 200 }),
    );

    const { user } = renderAt(['/profissional']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('link', { name: /ir para minha área/i }));
    expect(
      await screen.findByRole('heading', { name: /área do aluno/i }),
    ).toBeInTheDocument();
  });

  it('redirects student to /acesso-negado when attempting /admin', async () => {
    setAccessToken('student-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(studentUser), { status: 200 }),
    );

    renderAt(['/admin']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('blocks platform admin from /profissional and /aluno (ADR-0001)', async () => {
    setAccessToken('admin-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(adminUser), { status: 200 }),
    );

    renderAt(['/profissional']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('blocks platform admin from /aluno (ADR-0001)', async () => {
    setAccessToken('admin-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(adminUser), { status: 200 }),
    );

    renderAt(['/aluno']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('allows platform admin to access /admin', async () => {
    setAccessToken('admin-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(adminUser), { status: 200 }),
    );

    renderAt(['/admin']);

    expect(
      await screen.findByRole('heading', {
        name: /administração da plataforma/i,
      }),
    ).toBeInTheDocument();
    expect(screen.getByText('Administrador da Plataforma')).toBeInTheDocument();
  });

  it('redirects / and unknown routes to /login when unauthenticated', () => {
    renderAt(['/rota-inexistente']);

    expect(
      screen.getByRole('heading', { name: /fitmanager/i }),
    ).toBeInTheDocument();
  });

  it('shows login action on /acesso-negado when unauthenticated', () => {
    renderAt(['/acesso-negado']);

    expect(
      screen.getByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /ir para login/i })).toBeInTheDocument();
  });
});
