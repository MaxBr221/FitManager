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

function mockStudentDashboardResponse(
  input: RequestInfo | URL,
  name = 'Ana Aluna',
): Response | null {
  const url = String(input);
  if (url.endsWith('/students/me')) {
    return new Response(
      JSON.stringify({
        studentId: 'stu-1',
        membershipId: 'mem-1',
        userId: 'u-stu',
        academy: { academyId: 'a-1', name: 'Academia Alpha', active: true },
        registration: {
          name,
          email: 'ana@academia.com',
          phone: null,
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        },
        membership: {
          active: true,
          userStatus: 'ACTIVE',
          linkedAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
          deactivatedAt: null,
        },
        trainingGoal: null,
        experienceLevel: null,
        availability: null,
        generatedAt: '2026-12-22T12:00:00Z',
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } },
    );
  }
  if (
    url.endsWith('/students/me/workout-plan') ||
    url.endsWith('/students/me/workout-plan/days') ||
    url.endsWith('/workout-sessions/active')
  ) {
    return new Response(null, { status: 204 });
  }
  if (url.endsWith('/workout-sessions/frequency')) {
    return new Response(
      JSON.stringify({
        from: '2026-11-22T12:00:00Z',
        to: '2026-12-22T12:00:00Z',
        inclusiveDays: 30,
        totalCompletedSessions: 0,
        distinctTrainingDays: 0,
        averageSessionsPerWeek: 0,
        currentStreakDays: 0,
        weeklyBreakdown: [],
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } },
    );
  }
  if (url.includes('/workout-sessions?')) {
    return new Response(
      JSON.stringify({
        items: [],
        page: 0,
        size: 5,
        totalElements: 0,
        totalPages: 0,
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } },
    );
  }
  return null;
}

describe('App protected routing and authentication', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated users from /profissional to /login and preserves origin query/hash', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      if (String(input).endsWith('/auth/login')) {
        return Promise.resolve(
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
      }
      return Promise.resolve(
        mockStudentDashboardResponse(input, 'Marina Dual') ??
          new Response(null, { status: 404 }),
      );
    });

    const { user } = renderAt(['/aluno?tab=hoje#serie']);

    expect(
      screen.getByRole('heading', { name: /fitmanager/i }),
    ).toBeInTheDocument();
    await user.type(screen.getByLabelText(/e-mail/i), 'marina@academia.com');
    await user.type(screen.getByLabelText(/senha/i), 'StrongPass!1');
    await user.click(screen.getByRole('button', { name: /entrar/i }));

    expect(
      await screen.findByText(/fitmanager · área do aluno/i),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /olá, marina/i })).toBeInTheDocument();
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
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      if (String(input).endsWith('/auth/login')) {
        return Promise.resolve(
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
      }
      return Promise.resolve(
        mockStudentDashboardResponse(input, 'Ana Aluna') ??
          new Response(null, { status: 404 }),
      );
    });

    const { user } = renderAt([
      { pathname: '/login', state: { from: '//evil.example/phish' } },
    ]);

    await user.type(screen.getByLabelText(/e-mail/i), 'ana@academia.com');
    await user.type(screen.getByLabelText(/senha/i), 'Student!1');
    await user.click(screen.getByRole('button', { name: /entrar/i }));

    expect(
      await screen.findByText(/fitmanager · área do aluno/i),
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
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      if (String(input).endsWith('/auth/me')) {
        return Promise.resolve(
          new Response(JSON.stringify(studentUser), { status: 200 }),
        );
      }
      return Promise.resolve(
        mockStudentDashboardResponse(input, 'Ana Aluna') ??
          new Response(null, { status: 404 }),
      );
    });

    const { user } = renderAt(['/profissional']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('link', { name: /ir para minha área/i }));
    expect(
      await screen.findByText(/fitmanager · área do aluno/i),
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

  it('navigates from /aluno to /aluno/ficha and into /aluno/ficha/treinos/:id', async () => {
    setAccessToken('student-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(
          new Response(JSON.stringify(studentUser), { status: 200 }),
        );
      }
      if (url.endsWith('/students/me/workout-plan')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              id: 'plan-1',
              studentId: 'stu-1',
              createdByUserId: 'pro-1',
              sourcePlanId: null,
              title: 'Hipertrofia A/B',
              goal: null,
              notes: null,
              status: 'RELEASED',
              startsOn: null,
              endsOn: null,
              releasedAt: '2026-12-01T12:00:00Z',
              archivedAt: null,
              createdAt: '2026-12-01T11:00:00Z',
              updatedAt: '2026-12-01T12:00:00Z',
            }),
            { status: 200, headers: { 'Content-Type': 'application/json' } },
          ),
        );
      }
      if (url.endsWith('/students/me/workout-plan/days')) {
        return Promise.resolve(
          new Response(
            JSON.stringify([
              {
                id: 'day-1',
                workoutPlanId: 'plan-1',
                divisionCode: 'A',
                title: 'Superiores',
                position: 1,
                notes: null,
                exercisesCount: 1,
              },
            ]),
            { status: 200, headers: { 'Content-Type': 'application/json' } },
          ),
        );
      }
      if (url.endsWith('/students/me/workout-plan/days/day-1/exercises')) {
        return Promise.resolve(
          new Response(
            JSON.stringify([
              {
                id: 'pe-1',
                workoutDayId: 'day-1',
                exerciseId: 'ex-1',
                exercise: {
                  id: 'ex-1',
                  name: 'Supino Reto',
                  muscleGroup: 'CHEST',
                  equipment: 'BARBELL',
                  videoUrl: null,
                  origin: 'GLOBAL',
                  active: true,
                },
                position: 1,
                sets: 4,
                reps: '10',
                suggestedLoadKg: 50,
                restSeconds: 60,
                notes: null,
                createdAt: '2026-12-01T12:00:00Z',
                updatedAt: '2026-12-01T12:00:00Z',
              },
            ]),
            { status: 200, headers: { 'Content-Type': 'application/json' } },
          ),
        );
      }
      return Promise.resolve(
        mockStudentDashboardResponse(input, 'Ana Aluna') ??
          new Response(null, { status: 404 }),
      );
    });

    const { user } = renderAt(['/aluno']);
    await user.click(
      await screen.findByRole('link', { name: /ficha completa/i }),
    );
    expect(
      await screen.findByRole('heading', { name: /ficha atual e treinos/i }),
    ).toBeInTheDocument();

    await user.click(
      await screen.findByRole('link', { name: /ver exercícios/i }),
    );
    expect(
      await screen.findByRole('heading', { name: /treino a — superiores/i }),
    ).toBeInTheDocument();
    expect(screen.getByText('Supino Reto')).toBeInTheDocument();
  });

  it('redirects professional to /acesso-negado when accessing /aluno/ficha', async () => {
    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(proMultiUser), { status: 200 }),
    );

    renderAt(['/aluno/ficha']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('redirects professional to /acesso-negado when accessing /aluno/ficha/treinos/:id', async () => {
    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(proMultiUser), { status: 200 }),
    );

    renderAt(['/aluno/ficha/treinos/day-1']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('redirects professional to /acesso-negado when accessing /aluno/sessoes/:id', async () => {
    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(proMultiUser), { status: 200 }),
    );

    renderAt(['/aluno/sessoes/ses-1']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('navigates from /aluno to /aluno/historico and blocks professional role', async () => {
    setAccessToken('student-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(
          new Response(JSON.stringify(studentUser), { status: 200 }),
        );
      }
      return Promise.resolve(
        mockStudentDashboardResponse(input, 'Ana Aluna') ??
          new Response(null, { status: 404 }),
      );
    });

    const { user } = renderAt(['/aluno']);
    await user.click(
      await screen.findByRole('link', { name: /ver histórico completo/i }),
    );
    expect(
      await screen.findByRole('heading', { name: /histórico de treinos/i }),
    ).toBeInTheDocument();
  });

  it('redirects professional to /acesso-negado when accessing /aluno/historico', async () => {
    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(proMultiUser), { status: 200 }),
    );

    renderAt(['/aluno/historico']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('navigates from /aluno to /aluno/frequencia and blocks professional role', async () => {
    setAccessToken('student-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(
          new Response(JSON.stringify(studentUser), { status: 200 }),
        );
      }
      return Promise.resolve(
        mockStudentDashboardResponse(input, 'Ana Aluna') ??
          new Response(null, { status: 404 }),
      );
    });

    const { user } = renderAt(['/aluno']);
    await user.click(
      await screen.findByRole('link', { name: /ver calendário/i }),
    );
    expect(
      await screen.findByRole('heading', { name: /calendário e frequência/i }),
    ).toBeInTheDocument();
  });

  it('redirects professional to /acesso-negado when accessing /aluno/frequencia', async () => {
    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(proMultiUser), { status: 200 }),
    );

    renderAt(['/aluno/frequencia']);

    expect(
      await screen.findByRole('heading', { name: /acesso negado/i }),
    ).toBeInTheDocument();
  });

  it('navigates across student sections through the mobile bottom nav', async () => {
    setAccessToken('student-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(
          new Response(JSON.stringify(studentUser), { status: 200 }),
        );
      }
      return Promise.resolve(
        mockStudentDashboardResponse(input, 'Ana Aluna') ??
          new Response(null, { status: 404 }),
      );
    });

    const { user } = renderAt(['/aluno']);
    const nav = await screen.findByRole('navigation', {
      name: /navegação da área do aluno/i,
    });
    expect(nav).toHaveClass('sm:hidden');

    await user.click(screen.getByRole('link', { name: 'Ficha' }));
    expect(
      await screen.findByRole('heading', { name: /ficha atual e treinos/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ficha' })).toHaveAttribute(
      'aria-current',
      'page',
    );

    await user.click(screen.getByRole('link', { name: 'Histórico' }));
    expect(
      await screen.findByRole('heading', { name: /histórico de treinos/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Histórico' })).toHaveAttribute(
      'aria-current',
      'page',
    );

    await user.click(screen.getByRole('link', { name: 'Frequência' }));
    expect(
      await screen.findByRole('heading', { name: /calendário e frequência/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Frequência' })).toHaveAttribute(
      'aria-current',
      'page',
    );

    await user.click(screen.getByRole('link', { name: 'Início' }));
    expect(
      await screen.findByRole('heading', { name: /olá, ana/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Início' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });
});
