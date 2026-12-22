import { screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import {
  getAccessToken,
  getSelectedAcademyId,
  setAccessToken,
} from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { renderWithUser } from '../test/render.tsx';
import { StudentWorkoutPlanPage } from './StudentWorkoutPlanPage.tsx';

const singleStudent: AuthenticatedUser = {
  id: 'u-1',
  name: 'Ana Silva',
  email: 'ana@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
  ],
};

const multiStudent: AuthenticatedUser = {
  id: 'u-2',
  name: 'João Souza',
  email: 'joao@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
    { academyId: 'a-2', academyName: 'Academia Beta', role: 'STUDENT' },
  ],
};

const samplePlan = {
  id: 'plan-1',
  studentId: 'stu-1',
  createdByUserId: 'pro-1',
  sourcePlanId: null,
  title: 'Hipertrofia A/B',
  goal: 'Ganho de massa',
  notes: 'Controlar cadência',
  status: 'RELEASED',
  startsOn: '2026-12-01',
  endsOn: '2027-01-31',
  releasedAt: '2026-12-01T12:00:00Z',
  archivedAt: null,
  createdAt: '2026-12-01T11:00:00Z',
  updatedAt: '2026-12-01T12:00:00Z',
};

const sampleDays = [
  {
    id: 'day-1',
    workoutPlanId: 'plan-1',
    divisionCode: 'A',
    title: 'Superiores',
    position: 1,
    notes: 'Foco peito e costas',
    exercisesCount: 5,
  },
  {
    id: 'day-2',
    workoutPlanId: 'plan-1',
    divisionCode: 'B',
    title: 'Mobilidade',
    position: 2,
    notes: null,
    exercisesCount: 1,
  },
];

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderPlanPage() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/aluno/ficha']}>
      <AuthProvider>
        <Routes>
          <Route path="/aluno" element={<h1>Painel Aluno</h1>} />
          <Route path="/aluno/ficha" element={<StudentWorkoutPlanPage />} />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentWorkoutPlanPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows loading state while fetching workout plan and days', async () => {
    setAccessToken('stu-jwt');
    let release!: () => void;
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      if (String(input).endsWith('/auth/me')) {
        return jsonResponse(singleStudent);
      }
      await gate;
      return new Response(null, { status: 204 });
    });

    renderPlanPage();

    expect(
      await screen.findByText(/carregando sua ficha de treino/i),
    ).toBeInTheDocument();

    release();
    expect(
      await screen.findByRole('heading', {
        name: /nenhuma ficha liberada vigente/i,
      }),
    ).toBeInTheDocument();
  });

  it('renders current plan details and ordered divisions with singular/plural exercise count', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-plan')) return Promise.resolve(jsonResponse(samplePlan));
      return Promise.resolve(jsonResponse(sampleDays));
    });

    renderPlanPage();

    expect(await screen.findByText('Hipertrofia A/B')).toBeInTheDocument();
    expect(screen.getByText('Ganho de massa')).toBeInTheDocument();
    expect(screen.getByText('Controlar cadência')).toBeInTheDocument();
    expect(screen.getByText('01/12/2026 até 31/01/2027')).toBeInTheDocument();
    expect(screen.getByText('Superiores')).toBeInTheDocument();
    expect(screen.getByText('Foco peito e costas')).toBeInTheDocument();
    expect(screen.getByText('5 exercícios')).toBeInTheDocument();
    expect(screen.getByText('Mobilidade')).toBeInTheDocument();
    expect(screen.getByText('1 exercício')).toBeInTheDocument();
    const exerciseLinks = screen.getAllByRole('link', {
      name: /ver exercícios/i,
    });
    expect(exerciseLinks[0]).toHaveAttribute(
      'href',
      '/aluno/ficha/treinos/day-1',
    );
    expect(exerciseLinks[1]).toHaveAttribute(
      'href',
      '/aluno/ficha/treinos/day-2',
    );
  });

  it('shows error alert and retries on click', async () => {
    setAccessToken('stu-jwt');
    let fail = true;
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (fail) {
        return Promise.resolve(
          new Response(
            JSON.stringify({ status: 500, detail: 'Erro ao buscar ficha.' }),
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      if (url.endsWith('/workout-plan')) return Promise.resolve(jsonResponse(samplePlan));
      return Promise.resolve(jsonResponse(sampleDays));
    });

    const { user } = renderPlanPage();

    expect(await screen.findByText('Erro ao buscar ficha.')).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: /tentar novamente/i }));

    expect(await screen.findByText('Hipertrofia A/B')).toBeInTheDocument();
  });

  it('reloads plan and aborts previous request when switching academy', async () => {
    setAccessToken('multi-jwt');
    const alphaSignals: AbortSignal[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      const academyId = new Headers(init?.headers).get('X-Academy-Id');
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(multiStudent));
      if (academyId === 'a-1' && init?.signal) {
        alphaSignals.push(init.signal);
      }
      if (academyId === 'a-2' && url.endsWith('/workout-plan')) {
        return Promise.resolve(
          jsonResponse({ ...samplePlan, id: 'plan-beta', title: 'Ficha Beta' }),
        );
      }
      if (academyId === 'a-2' && url.endsWith('/days')) {
        return Promise.resolve(jsonResponse(sampleDays));
      }
      return Promise.resolve(new Response(null, { status: 204 }));
    });

    const { user } = renderPlanPage();

    expect(
      await screen.findByRole('heading', {
        name: /nenhuma ficha liberada vigente/i,
      }),
    ).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/academia ativa/i), 'a-2');

    expect(await screen.findByText('Ficha Beta')).toBeInTheDocument();
    expect(getSelectedAcademyId()).toBe('a-2');
    expect(alphaSignals.length).toBeGreaterThan(0);
    expect(alphaSignals.every((signal) => signal.aborted)).toBe(true);
  });

  it('clears session and redirects to /login without calling /logout on 401', async () => {
    setAccessToken('revoked-jwt');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      if (String(input).endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudent));
      }
      return Promise.resolve(
        new Response(JSON.stringify({ status: 401 }), { status: 401 }),
      );
    });

    renderPlanPage();

    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => expect(getAccessToken()).toBeNull());
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });
});
