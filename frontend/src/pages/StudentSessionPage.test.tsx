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
import { StudentSessionPage } from './StudentSessionPage.tsx';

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

const sampleSession = {
  id: 'ses-1',
  studentId: 'stu-1',
  workoutPlanId: 'plan-1',
  workoutDayId: 'day-1',
  status: 'IN_PROGRESS',
  startedAt: '2026-12-22T12:00:00Z',
  completedAt: null,
  cancelledAt: null,
  notes: 'Focar em técnica',
  createdAt: '2026-12-22T12:00:00Z',
  updatedAt: '2026-12-22T12:00:00Z',
  summary: {
    prescribedExercisesCount: 1,
    completedPrescribedExercisesCount: 0,
    skippedPrescribedExercisesCount: 0,
    extraExercisesCount: 0,
    completedSetsCount: 0,
    totalVolumeKg: null,
  },
  exercises: [
    {
      id: 'ee-1',
      exerciseId: 'ex-1',
      position: 1,
      origin: 'PRESCRIBED',
      prescribed: {
        prescribedExerciseId: 'pe-1',
        sets: 4,
        reps: '8-10',
        loadKg: 60,
        restSeconds: 90,
      },
      performed: {
        status: 'PENDING',
        notes: null,
        totalSets: 0,
        completedSets: 0,
        totalCompletedReps: 0,
        maxCompletedLoadKg: null,
        totalVolumeKg: null,
      },
      createdAt: '2026-12-22T12:00:00Z',
      updatedAt: '2026-12-22T12:00:00Z',
      sets: [],
    },
  ],
};

const samplePrescribed = [
  {
    id: 'pe-1',
    workoutDayId: 'day-1',
    exerciseId: 'ex-1',
    exercise: {
      id: 'ex-1',
      name: 'Supino Reto',
      muscleGroup: 'CHEST',
      equipment: 'BARBELL',
      videoUrl: 'https://www.youtube.com/embed/rT7DgCr-3pg',
      origin: 'GLOBAL',
      active: true,
    },
    position: 1,
    sets: 4,
    reps: '8-10',
    suggestedLoadKg: 60,
    restSeconds: 90,
    notes: null,
    createdAt: '2026-12-01T12:00:00Z',
    updatedAt: '2026-12-01T12:00:00Z',
  },
];

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderSessionPage(sessionId = 'ses-1') {
  return renderWithUser(
    <MemoryRouter initialEntries={[`/aluno/sessoes/${sessionId}`]}>
      <AuthProvider>
        <Routes>
          <Route path="/aluno" element={<h1>Painel Aluno</h1>} />
          <Route path="/aluno/sessoes/:sessionId" element={<StudentSessionPage />} />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentSessionPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows loading state while fetching session details', async () => {
    setAccessToken('stu-jwt');
    let release!: () => void;
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      if (String(input).endsWith('/auth/me')) return jsonResponse(singleStudent);
      await gate;
      return jsonResponse({ ...sampleSession, workoutDayId: null, exercises: [] });
    });

    renderSessionPage();
    expect(
      await screen.findByText(/carregando sessão de treino/i),
    ).toBeInTheDocument();

    release();
    expect(
      await screen.findByText(/sessão avulsa iniciada sem exercícios ainda/i),
    ).toBeInTheDocument();
  });

  it('renders started session with resolved exercise name, snapshot and video button', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(jsonResponse(sampleSession));
      }
      return Promise.resolve(jsonResponse(samplePrescribed));
    });

    renderSessionPage();

    expect(
      await screen.findByRole('heading', { name: /sessão de treino/i }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Em andamento')).toBeInTheDocument();
    expect(screen.getByText('Focar em técnica')).toBeInTheDocument();
    expect(screen.getByText('Supino Reto')).toBeInTheDocument();
    expect(screen.getByText('Prescrito')).toBeInTheDocument();
    expect(screen.getByText('Pendente')).toBeInTheDocument();
    expect(screen.getByText('60 kg')).toBeInTheDocument();
    expect(screen.getByText('1 min 30 s')).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: /ver vídeo demonstrativo/i }),
    ).toBeInTheDocument();
  });

  it('renders friendly not-found state on 404 and aborts prior fetch on academy switch', async () => {
    setAccessToken('multi-jwt');
    const alphaSignals: AbortSignal[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      const academyId = new Headers(init?.headers).get('X-Academy-Id');
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(multiStudent));
      if (academyId === 'a-1' && init?.signal) {
        alphaSignals.push(init.signal);
      }
      if (academyId === 'a-2' && url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(
          new Response(JSON.stringify({ status: 404 }), { status: 404 }),
        );
      }
      if (url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(jsonResponse(sampleSession));
      }
      return Promise.resolve(jsonResponse(samplePrescribed));
    });

    const { user } = renderSessionPage();
    expect(await screen.findByText('Supino Reto')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/academia ativa/i), 'a-2');
    expect(
      await screen.findByRole('heading', { name: /sessão não encontrada/i }),
    ).toBeInTheDocument();
    expect(getSelectedAcademyId()).toBe('a-2');
    expect(alphaSignals.length).toBeGreaterThan(0);
    expect(alphaSignals.every((signal) => signal.aborted)).toBe(true);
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
            JSON.stringify({ status: 500, detail: 'Erro ao carregar sessão.' }),
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      return Promise.resolve(
        jsonResponse({ ...sampleSession, workoutDayId: null, exercises: [] }),
      );
    });

    const { user } = renderSessionPage();
    expect(await screen.findByText('Erro ao carregar sessão.')).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: /tentar novamente/i }));
    expect(
      await screen.findByText(/sessão avulsa iniciada sem exercícios ainda/i),
    ).toBeInTheDocument();
  });

  it('falls back to positional exercise name when catalog lookup fails', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(jsonResponse(sampleSession));
      }
      return Promise.resolve(new Response(JSON.stringify({ status: 404 }), { status: 404 }));
    });

    renderSessionPage();
    expect(await screen.findByText('Exercício #1')).toBeInTheDocument();
  });

  it('clears session and redirects to /login without calling /logout on 401', async () => {
    setAccessToken('revoked-jwt');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      if (String(input).endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      return Promise.resolve(
        new Response(JSON.stringify({ status: 401 }), { status: 401 }),
      );
    });

    renderSessionPage();
    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => expect(getAccessToken()).toBeNull());
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });
});
