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
import { StudentWorkoutDayPage } from './StudentWorkoutDayPage.tsx';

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

const sampleDays = [
  {
    id: 'day-1',
    workoutPlanId: 'plan-1',
    divisionCode: 'A',
    title: 'Superiores',
    position: 1,
    notes: 'Aquecer ombros antes',
    exercisesCount: 2,
  },
];

const sampleExercises = [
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
    suggestedLoadKg: 60.5,
    restSeconds: 90,
    notes: 'Descida controlada\nPausa no peito',
    createdAt: '2026-12-01T12:00:00Z',
    updatedAt: '2026-12-01T12:00:00Z',
  },
  {
    id: 'pe-2',
    workoutDayId: 'day-1',
    exerciseId: 'ex-2',
    exercise: {
      id: 'ex-2',
      name: 'Crucifixo Antigo',
      muscleGroup: 'CHEST',
      equipment: 'MACHINE',
      videoUrl: 'javascript:alert(1)',
      origin: 'CUSTOM',
      active: false,
    },
    position: 2,
    sets: 3,
    reps: '12',
    suggestedLoadKg: null,
    restSeconds: 60,
    notes: null,
    createdAt: '2026-12-01T12:00:00Z',
    updatedAt: '2026-12-01T12:00:00Z',
  },
  {
    id: 'pe-3',
    workoutDayId: 'day-1',
    exerciseId: 'ex-3',
    exercise: {
      id: 'ex-3',
      name: 'Tríceps Corda',
      muscleGroup: 'TRICEPS',
      equipment: 'CABLE',
      videoUrl: null,
      origin: 'GLOBAL',
      active: true,
    },
    position: 3,
    sets: 3,
    reps: '12',
    suggestedLoadKg: null,
    restSeconds: 45,
    notes: null,
    createdAt: '2026-12-01T12:00:00Z',
    updatedAt: '2026-12-01T12:00:00Z',
  },
  {
    id: 'pe-4',
    workoutDayId: 'day-1',
    exerciseId: 'ex-4',
    exercise: {
      id: 'ex-4',
      name: 'Desenvolvimento',
      muscleGroup: 'SHOULDERS',
      equipment: 'DUMBBELL',
      videoUrl: 'https://evil.example/embed/rT7DgCr-3pg',
      origin: 'GLOBAL',
      active: true,
    },
    position: 4,
    sets: 3,
    reps: '10',
    suggestedLoadKg: null,
    restSeconds: 60,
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

function renderDayPage(workoutDayId = 'day-1') {
  return renderWithUser(
    <MemoryRouter initialEntries={[`/aluno/ficha/treinos/${workoutDayId}`]}>
      <AuthProvider>
        <Routes>
          <Route path="/aluno/ficha" element={<h1>Ficha atual e treinos</h1>} />
          <Route
            path="/aluno/ficha/treinos/:workoutDayId"
            element={<StudentWorkoutDayPage />}
          />
          <Route
            path="/aluno/sessoes/:sessionId"
            element={<h1>Sessão iniciada</h1>}
          />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentWorkoutDayPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows loading state while fetching day exercises', async () => {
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
      if (String(input).endsWith('/exercises')) {
        return jsonResponse([]);
      }
      return jsonResponse(sampleDays);
    });

    renderDayPage();

    expect(
      await screen.findByText(/carregando exercícios do treino/i),
    ).toBeInTheDocument();

    release();
    expect(
      await screen.findByText(/nenhum exercício prescrito nesta divisão/i),
    ).toBeInTheDocument();
  });

  it('renders ordered exercises with sets, reps, suggested load, rest, notes and inactive badge', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/exercises')) return Promise.resolve(jsonResponse(sampleExercises));
      return Promise.resolve(jsonResponse(sampleDays));
    });

    renderDayPage();

    expect(
      await screen.findByRole('heading', { name: /treino a — superiores/i }),
    ).toBeInTheDocument();
    expect(screen.getByText('Aquecer ombros antes')).toBeInTheDocument();
    expect(screen.getByText('Supino Reto')).toBeInTheDocument();
    expect(screen.getByText('Peito · Barra')).toBeInTheDocument();
    expect(screen.getByText('8-10')).toBeInTheDocument();
    expect(screen.getByText('60,5 kg')).toBeInTheDocument();
    expect(screen.getByText('1 min 30 s')).toBeInTheDocument();
    expect(screen.getByText(/descida controlada/i)).toBeInTheDocument();
    expect(screen.getByText('Crucifixo Antigo')).toBeInTheDocument();
    expect(screen.getByText('Inativo no catálogo')).toBeInTheDocument();
    expect(screen.getAllByText('Livre / a definir')).toHaveLength(3);
    expect(screen.getAllByText('1 min')).toHaveLength(2);
  });

  it('toggles lazy-loaded safe iframe only for exercises with valid video URL', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/exercises')) return Promise.resolve(jsonResponse(sampleExercises));
      return Promise.resolve(jsonResponse(sampleDays));
    });

    const { user } = renderDayPage();

    expect(await screen.findByText('Supino Reto')).toBeInTheDocument();
    const videoButtons = screen.getAllByRole('button', {
      name: /ver vídeo demonstrativo/i,
    });
    // Crucifixo Antigo possui javascript:alert(1) e não deve exibir botão nem player
    expect(videoButtons).toHaveLength(1);
    expect(screen.queryByTitle(/vídeo demonstrativo/i)).not.toBeInTheDocument();

    await user.click(videoButtons[0]);

    const iframe = screen.getByTitle('Vídeo demonstrativo: Supino Reto');
    expect(iframe).toHaveAttribute(
      'src',
      'https://www.youtube.com/embed/rT7DgCr-3pg',
    );
    expect(iframe).toHaveAttribute('loading', 'lazy');
    expect(iframe).toHaveAttribute(
      'referrerpolicy',
      'strict-origin-when-cross-origin',
    );
    expect(iframe).toHaveAttribute(
      'sandbox',
      'allow-scripts allow-same-origin allow-presentation',
    );
    const externalLink = screen.getByRole('link', {
      name: /abrir no youtube/i,
    });
    expect(externalLink).toHaveAttribute(
      'href',
      'https://www.youtube.com/watch?v=rT7DgCr-3pg',
    );
    expect(externalLink).toHaveAttribute('target', '_blank');
    expect(externalLink).toHaveAttribute('rel', 'noopener noreferrer');

    await user.click(screen.getByRole('button', { name: /ocultar vídeo/i }));
    expect(screen.queryByTitle(/vídeo demonstrativo/i)).not.toBeInTheDocument();
  });

  it('renders friendly not-found state when API returns 404', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/exercises')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({ status: 404, detail: 'Divisão de treino não encontrada.' }),
            { status: 404, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      return Promise.resolve(new Response(null, { status: 204 }));
    });

    renderDayPage('day-other');

    expect(
      await screen.findByRole('heading', {
        name: /treino não encontrado na ficha atual/i,
      }),
    ).toBeInTheDocument();
  });

  it('shows error alert with retry and aborts prior fetch when switching academy', async () => {
    setAccessToken('multi-jwt');
    const alphaSignals: AbortSignal[] = [];
    let fail = true;

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      const academyId = new Headers(init?.headers).get('X-Academy-Id');
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(multiStudent));
      if (academyId === 'a-1' && init?.signal) {
        alphaSignals.push(init.signal);
      }
      if (url.endsWith('/exercises') && fail) {
        return Promise.resolve(
          new Response(
            JSON.stringify({ status: 500, detail: 'Falha ao buscar exercícios.' }),
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      if (academyId === 'a-2' && url.endsWith('/exercises')) {
        return Promise.resolve(
          new Response(JSON.stringify({ status: 404 }), { status: 404 }),
        );
      }
      if (url.endsWith('/exercises')) {
        return Promise.resolve(jsonResponse(sampleExercises));
      }
      return Promise.resolve(jsonResponse(sampleDays));
    });

    const { user } = renderDayPage();

    expect(
      await screen.findByText('Falha ao buscar exercícios.'),
    ).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: /tentar novamente/i }));
    expect(await screen.findByText('Supino Reto')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/academia ativa/i), 'a-2');
    expect(
      await screen.findByRole('heading', {
        name: /treino não encontrado na ficha atual/i,
      }),
    ).toBeInTheDocument();
    expect(getSelectedAcademyId()).toBe('a-2');
    expect(alphaSignals.length).toBeGreaterThan(0);
    expect(alphaSignals.every((signal) => signal.aborted)).toBe(true);
  });

  it('starts a workout session from the division and navigates to session route', async () => {
    setAccessToken('stu-jwt');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-sessions') && init?.method === 'POST') {
        return Promise.resolve(
          jsonResponse(
            {
              id: 'ses-created',
              studentId: 'stu-1',
              workoutPlanId: 'plan-1',
              workoutDayId: 'day-1',
              status: 'IN_PROGRESS',
              startedAt: '2026-12-22T12:00:00Z',
              completedAt: null,
              cancelledAt: null,
              notes: null,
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
              exercises: [],
            },
            201,
          ),
        );
      }
      if (url.endsWith('/exercises')) return Promise.resolve(jsonResponse(sampleExercises));
      return Promise.resolve(jsonResponse(sampleDays));
    });

    const { user } = renderDayPage();
    await user.click(
      await screen.findByRole('button', { name: /iniciar treino/i }),
    );

    expect(
      await screen.findByRole('heading', { name: /sessão iniciada/i }),
    ).toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/workout-sessions',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ workoutDayId: 'day-1', notes: null }),
      }),
    );
  });

  it('shows conflict alert on 409 and navigates to active session when requested', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-sessions') && init?.method === 'POST') {
        return Promise.resolve(
          new Response(JSON.stringify({ status: 409 }), { status: 409 }),
        );
      }
      if (url.endsWith('/workout-sessions/active')) {
        return Promise.resolve(jsonResponse({ id: 'ses-existing' }));
      }
      if (url.endsWith('/exercises')) return Promise.resolve(jsonResponse(sampleExercises));
      return Promise.resolve(jsonResponse(sampleDays));
    });

    const { user } = renderDayPage();
    await user.click(
      await screen.findByRole('button', { name: /iniciar treino/i }),
    );

    expect(
      await screen.findByText(/já possui um treino em andamento/i),
    ).toBeInTheDocument();
    await user.click(
      screen.getByRole('button', { name: /continuar treino em andamento/i }),
    );
    expect(
      await screen.findByRole('heading', { name: /sessão iniciada/i }),
    ).toBeInTheDocument();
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

    renderDayPage();

    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => expect(getAccessToken()).toBeNull());
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });
});
