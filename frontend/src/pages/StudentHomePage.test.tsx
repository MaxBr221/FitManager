import { screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { getAccessToken, getSelectedAcademyId, setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { renderWithUser } from '../test/render.tsx';
import { StudentHomePage } from './StudentHomePage.tsx';

const singleStudentUser: AuthenticatedUser = {
  id: 'u-1',
  name: 'Ana Silva',
  email: 'ana@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
  ],
};

const multiStudentUser: AuthenticatedUser = {
  id: 'u-2',
  name: 'João Souza',
  email: 'joao@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
    { academyId: 'a-2', academyName: 'Academia Beta', role: 'STUDENT' },
  ],
};

function profileFor(academyId: string, academyName: string, name: string) {
  return {
    studentId: `stu-${academyId}`,
    membershipId: `mem-${academyId}`,
    userId: 'u-1',
    academy: { academyId, name: academyName, active: true },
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
    trainingGoal: 'Hipertrofia',
    experienceLevel: 'INTERMEDIATE',
    availability: 'Seg, Qua e Sex',
    generatedAt: '2026-12-22T12:00:00Z',
  };
}

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderStudentPage() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/aluno']}>
      <AuthProvider>
        <Routes>
          <Route path="/aluno" element={<StudentHomePage />} />
          <Route
            path="/aluno/sessoes/:sessionId"
            element={<h1>Sessão ativa aberta</h1>}
          />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentHomePage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows loading indicator while dashboard data is in flight', async () => {
    setAccessToken('stu-jwt');
    let releaseDashboard!: () => void;
    const gate = new Promise<void>((resolve) => {
      releaseDashboard = resolve;
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return jsonResponse(singleStudentUser);
      }
      await gate;
      return new Response(null, { status: 204 });
    });

    renderStudentPage();

    expect(
      await screen.findByText(/carregando seu painel de treinos/i),
    ).toBeInTheDocument();

    releaseDashboard();
    expect(
      await screen.findByText(/nenhuma ficha liberada vigente no momento/i),
    ).toBeInTheDocument();
  });

  it('renders full dashboard data including active session, workout plan, metrics, profile and recent sessions', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudentUser));
      }
      if (url.endsWith('/students/me')) {
        return Promise.resolve(
          jsonResponse(profileFor('a-1', 'Academia Alpha', 'Ana Silva')),
        );
      }
      if (url.endsWith('/students/me/workout-plan')) {
        return Promise.resolve(
          jsonResponse({
            id: 'plan-1',
            studentId: 'stu-a-1',
            createdByUserId: 'pro-1',
            sourcePlanId: null,
            title: 'Treino Hipertrofia A/B',
            goal: 'Ganho muscular',
            notes: null,
            status: 'RELEASED',
            startsOn: '2026-12-01',
            endsOn: '2027-01-31',
            releasedAt: '2026-12-01T12:00:00Z',
            archivedAt: null,
            createdAt: '2026-12-01T11:00:00Z',
            updatedAt: '2026-12-01T12:00:00Z',
          }),
        );
      }
      if (url.endsWith('/workout-sessions/active')) {
        return Promise.resolve(
          jsonResponse({
            id: 'ses-active',
            studentId: 'stu-a-1',
            workoutPlanId: 'plan-1',
            workoutDayId: 'day-1',
            status: 'IN_PROGRESS',
            startedAt: '2026-12-22T11:00:00Z',
            completedAt: null,
            cancelledAt: null,
            notes: null,
            createdAt: '2026-12-22T11:00:00Z',
            updatedAt: '2026-12-22T11:10:00Z',
            summary: {
              prescribedExercisesCount: 6,
              completedPrescribedExercisesCount: 2,
              skippedPrescribedExercisesCount: 0,
              extraExercisesCount: 0,
              completedSetsCount: 6,
              totalVolumeKg: 480,
            },
          }),
        );
      }
      if (url.endsWith('/workout-sessions/frequency')) {
        return Promise.resolve(
          jsonResponse({
            from: '2026-11-22T12:00:00Z',
            to: '2026-12-22T12:00:00Z',
            inclusiveDays: 30,
            totalCompletedSessions: 12,
            distinctTrainingDays: 11,
            averageSessionsPerWeek: 2.8,
            currentStreakDays: 3,
            weeklyBreakdown: [],
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({
          items: [
            {
              id: 'ses-1',
              studentId: 'stu-a-1',
              workoutPlanId: 'plan-1',
              workoutDayId: 'day-1',
              status: 'COMPLETED',
              startedAt: '2026-12-21T10:00:00Z',
              completedAt: '2026-12-21T11:00:00Z',
              cancelledAt: null,
              notes: null,
              summary: {
                prescribedExercisesCount: 5,
                completedPrescribedExercisesCount: 5,
                skippedPrescribedExercisesCount: 0,
                extraExercisesCount: 0,
                completedSetsCount: 15,
                totalVolumeKg: 2400,
              },
            },
          ],
          page: 0,
          size: 5,
          totalElements: 1,
          totalPages: 1,
        }),
      );
    });

    renderStudentPage();

    expect(
      await screen.findByRole('heading', { name: /olá, ana/i }),
    ).toBeInTheDocument();
    expect(await screen.findByText(/treino em andamento/i)).toBeInTheDocument();
    expect(screen.getByText('2 de 6 exercícios concluídos')).toBeInTheDocument();
    expect(
      screen.getByRole('link', { name: /continuar treino →/i }),
    ).toHaveAttribute('href', '/aluno/sessoes/ses-active');
    expect(screen.getByText('Treino Hipertrofia A/B')).toBeInTheDocument();
    expect(screen.getByText('12')).toBeInTheDocument();
    expect(screen.getByText('2,8')).toBeInTheDocument();
    expect(screen.getByText('3 dias')).toBeInTheDocument();
    expect(screen.getByText('Hipertrofia')).toBeInTheDocument();
    expect(screen.getByText('Intermediário')).toBeInTheDocument();
    expect(screen.getByText('Seg, Qua e Sex')).toBeInTheDocument();
    expect(screen.getByText(/15 séries concluídas/i)).toBeInTheDocument();
    expect(screen.getByText(/2\.400 kg/)).toBeInTheDocument();
    expect(screen.getByText('Academia Alpha')).toBeInTheDocument();
  });

  it('shows friendly empty states when student has no active session, no current plan and no history', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudentUser));
      }
      if (url.endsWith('/students/me')) {
        return Promise.resolve(
          jsonResponse({
            ...profileFor('a-1', 'Academia Alpha', 'Ana Silva'),
            trainingGoal: null,
            experienceLevel: null,
            availability: null,
          }),
        );
      }
      if (
        url.endsWith('/students/me/workout-plan') ||
        url.endsWith('/workout-sessions/active')
      ) {
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      if (url.endsWith('/workout-sessions/frequency')) {
        return Promise.resolve(
          jsonResponse({
            from: '2026-11-22T12:00:00Z',
            to: '2026-12-22T12:00:00Z',
            inclusiveDays: 30,
            totalCompletedSessions: 0,
            distinctTrainingDays: 0,
            averageSessionsPerWeek: 0,
            currentStreakDays: 0,
            weeklyBreakdown: [],
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({
          items: [],
          page: 0,
          size: 5,
          totalElements: 0,
          totalPages: 0,
        }),
      );
    });

    const { user } = renderStudentPage();

    expect(
      await screen.findByText(/nenhuma ficha liberada vigente no momento/i),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/nenhuma sessão registrada ainda/i),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: /iniciar treino avulso/i }),
    ).toBeInTheDocument();
    expect(screen.queryByText(/treino em andamento/i)).not.toBeInTheDocument();

    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      jsonResponse(
        {
          id: 'ses-free',
          studentId: 'stu-a-1',
          workoutPlanId: null,
          workoutDayId: null,
          status: 'IN_PROGRESS',
          startedAt: '2026-12-22T12:00:00Z',
          completedAt: null,
          cancelledAt: null,
          notes: null,
          createdAt: '2026-12-22T12:00:00Z',
          updatedAt: '2026-12-22T12:00:00Z',
          summary: {
            prescribedExercisesCount: 0,
            completedPrescribedExercisesCount: 0,
            skippedPrescribedExercisesCount: 0,
            extraExercisesCount: 0,
            completedSetsCount: 0,
            totalVolumeKg: null,
          },
          exercises: [],
        },
        201,
      ),
    );
    await user.click(
      screen.getByRole('button', { name: /iniciar treino avulso/i }),
    );
    expect(
      await screen.findByRole('heading', { name: /sessão ativa aberta/i }),
    ).toBeInTheDocument();
  });

  it('isolates partial section failure and reloads when clicking Tentar novamente', async () => {
    setAccessToken('stu-jwt');
    let failFrequency = true;
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudentUser));
      }
      if (url.endsWith('/students/me')) {
        return Promise.resolve(
          jsonResponse(profileFor('a-1', 'Academia Alpha', 'Ana Silva')),
        );
      }
      if (
        url.endsWith('/students/me/workout-plan') ||
        url.endsWith('/workout-sessions/active')
      ) {
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      if (url.endsWith('/workout-sessions/frequency')) {
        if (failFrequency) {
          return Promise.resolve(
            new Response(
              JSON.stringify({ status: 500, detail: 'Erro temporário na frequência.' }),
              { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
            ),
          );
        }
        return Promise.resolve(
          jsonResponse({
            from: '2026-11-22T12:00:00Z',
            to: '2026-12-22T12:00:00Z',
            inclusiveDays: 30,
            totalCompletedSessions: 4,
            distinctTrainingDays: 4,
            averageSessionsPerWeek: 0.9,
            currentStreakDays: 1,
            weeklyBreakdown: [],
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({ items: [], page: 0, size: 5, totalElements: 0, totalPages: 0 }),
      );
    });

    const { user } = renderStudentPage();

    expect(
      await screen.findByText('Erro temporário na frequência.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Hipertrofia')).toBeInTheDocument();

    failFrequency = false;
    await user.click(screen.getByRole('button', { name: /tentar novamente/i }));

    expect(await screen.findByText('0,9')).toBeInTheDocument();
    expect(
      screen.queryByText('Erro temporário na frequência.'),
    ).not.toBeInTheDocument();
  });

  it('reloads dashboard with updated X-Academy-Id when switching academy', async () => {
    setAccessToken('multi-jwt');
    const seenAcademyHeaders: string[] = [];
    const alphaSignals: AbortSignal[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      const headers = new Headers(init?.headers);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(multiStudentUser));
      }
      const academyId = headers.get('X-Academy-Id') ?? '';
      if (academyId === 'a-1' && init?.signal) {
        alphaSignals.push(init.signal);
      }
      if (url.endsWith('/students/me')) {
        seenAcademyHeaders.push(academyId);
        const academyName = academyId === 'a-2' ? 'Academia Beta' : 'Academia Alpha';
        return Promise.resolve(
          jsonResponse(profileFor(academyId, academyName, 'João Souza')),
        );
      }
      if (url.endsWith('/students/me/workout-plan')) {
        if (academyId === 'a-2') {
          return Promise.resolve(
            jsonResponse({
              id: 'plan-beta',
              studentId: 'stu-a-2',
              createdByUserId: 'pro-2',
              sourcePlanId: null,
              title: 'Ficha Exclusiva Beta',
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
          );
        }
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      if (url.endsWith('/workout-sessions/active')) {
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      if (url.endsWith('/workout-sessions/frequency')) {
        return Promise.resolve(
          jsonResponse({
            from: '2026-11-22T12:00:00Z',
            to: '2026-12-22T12:00:00Z',
            inclusiveDays: 30,
            totalCompletedSessions: 0,
            distinctTrainingDays: 0,
            averageSessionsPerWeek: 0,
            currentStreakDays: 0,
            weeklyBreakdown: [],
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({ items: [], page: 0, size: 5, totalElements: 0, totalPages: 0 }),
      );
    });

    const { user } = renderStudentPage();

    expect(
      await screen.findByText(/nenhuma ficha liberada vigente no momento/i),
    ).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/academia ativa/i), 'a-2');

    expect(await screen.findByText('Ficha Exclusiva Beta')).toBeInTheDocument();
    expect(getSelectedAcademyId()).toBe('a-2');
    expect(seenAcademyHeaders).toContain('a-1');
    expect(seenAcademyHeaders).toContain('a-2');
    expect(alphaSignals.length).toBeGreaterThan(0);
    expect(alphaSignals.every((signal) => signal.aborted)).toBe(true);
  });

  it('clears session and redirects to /login without calling /logout on 401 from dashboard API', async () => {
    setAccessToken('expired-during-session');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudentUser));
      }
      return Promise.resolve(
        new Response(JSON.stringify({ status: 401, detail: 'Token revogado.' }), {
          status: 401,
          headers: { 'Content-Type': 'application/problem+json' },
        }),
      );
    });

    renderStudentPage();

    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(getAccessToken()).toBeNull();
    });
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });
});
