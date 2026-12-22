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

  it('registers a set and reloads server-calculated session summary totals', async () => {
    setAccessToken('stu-jwt');
    let added = false;

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockImplementation((input, init) => {
        const url = String(input);
        if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
        if (url.endsWith('/sets') && init?.method === 'POST') {
          added = true;
          return Promise.resolve(
            jsonResponse(
              {
                id: 'set-1',
                setNumber: 1,
                performedReps: 10,
                performedLoadKg: 60,
                completed: true,
                notes: null,
                createdAt: '2026-12-22T12:05:00Z',
                updatedAt: '2026-12-22T12:05:00Z',
              },
              201,
            ),
          );
        }
        if (url.endsWith('/workout-sessions/ses-1')) {
          if (!added) {
            return Promise.resolve(jsonResponse(sampleSession));
          }
          return Promise.resolve(
            jsonResponse({
              ...sampleSession,
              summary: {
                ...sampleSession.summary,
                completedSetsCount: 1,
                totalVolumeKg: 600,
              },
              exercises: [
                {
                  ...sampleSession.exercises[0],
                  sets: [
                    {
                      id: 'set-1',
                      setNumber: 1,
                      performedReps: 10,
                      performedLoadKg: 60,
                      completed: true,
                      notes: null,
                      createdAt: '2026-12-22T12:05:00Z',
                      updatedAt: '2026-12-22T12:05:00Z',
                    },
                  ],
                },
              ],
            }),
          );
        }
        return Promise.resolve(jsonResponse(samplePrescribed));
      });

    const { user } = renderSessionPage();
    expect(await screen.findByText('Supino Reto')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/repetições/i), '10');
    await user.type(screen.getByLabelText(/carga \(kg\)/i), '60');
    await user.click(screen.getByRole('button', { name: /adicionar série/i }));

    expect(await screen.findByText('600 kg')).toBeInTheDocument();
    expect(screen.getByText('Série 1')).toBeInTheDocument();
    expect(
      fetchSpy.mock.calls.some(
        ([url, init]) =>
          String(url).endsWith('/workout-sessions/ses-1/exercises/ee-1/sets') &&
          init?.method === 'POST',
      ),
    ).toBe(true);
  });

  it('keeps sets strictly read-only when session is COMPLETED', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(
          jsonResponse({
            ...sampleSession,
            status: 'COMPLETED',
            completedAt: '2026-12-22T13:00:00Z',
            exercises: [
              {
                ...sampleSession.exercises[0],
                sets: [
                  {
                    id: 'set-1',
                    setNumber: 1,
                    performedReps: 10,
                    performedLoadKg: 60,
                    completed: true,
                    notes: null,
                    createdAt: '2026-12-22T12:05:00Z',
                    updatedAt: '2026-12-22T12:05:00Z',
                  },
                ],
              },
            ],
          }),
        );
      }
      return Promise.resolve(jsonResponse(samplePrescribed));
    });

    renderSessionPage();
    expect(await screen.findByText('Série 1')).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /adicionar série/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /editar/i }),
    ).not.toBeInTheDocument();
  });

  it('completes, skips and reopens an exercise updating status from server', async () => {
    setAccessToken('stu-jwt');
    let currentStatus: 'PENDING' | 'COMPLETED' | 'SKIPPED' = 'PENDING';

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/exercises/ee-1') && init?.method === 'PATCH') {
        const body = JSON.parse(String(init.body)) as { status: 'PENDING' | 'COMPLETED' | 'SKIPPED' };
        currentStatus = body.status;
        return Promise.resolve(
          jsonResponse({
            ...sampleSession.exercises[0],
            performed: {
              ...sampleSession.exercises[0].performed,
              status: currentStatus,
            },
          }),
        );
      }
      if (url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(
          jsonResponse({
            ...sampleSession,
            exercises: [
              {
                ...sampleSession.exercises[0],
                performed: {
                  ...sampleSession.exercises[0].performed,
                  status: currentStatus,
                },
              },
            ],
          }),
        );
      }
      return Promise.resolve(jsonResponse(samplePrescribed));
    });

    const { user } = renderSessionPage();
    await user.click(
      await screen.findByRole('button', { name: /concluir exercício/i }),
    );
    expect(await screen.findByText('Concluído')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /pular/i }));
    expect(await screen.findByText('Pulado')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /reabrir/i }));
    expect(await screen.findByText('Pendente')).toBeInTheDocument();
  });

  it('finalizes session with inline confirmation and switches immediately to read-only COMPLETED', async () => {
    setAccessToken('stu-jwt');
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockImplementation((input, init) => {
        const url = String(input);
        if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
        if (url.endsWith('/workout-sessions/ses-1/complete') && init?.method === 'PATCH') {
          return Promise.resolve(
            jsonResponse({
              ...sampleSession,
              status: 'COMPLETED',
              completedAt: '2026-12-22T13:00:00Z',
              notes: 'Treino excelente',
            }),
          );
        }
        if (url.endsWith('/workout-sessions/ses-1')) {
          return Promise.resolve(jsonResponse(sampleSession));
        }
        return Promise.resolve(jsonResponse(samplePrescribed));
      });

    const { user } = renderSessionPage();
    await user.type(
      await screen.findByLabelText(/observações finais/i),
      'Treino excelente',
    );
    await user.click(
      screen.getByRole('button', { name: /finalizar sessão/i }),
    );
    expect(
      screen.getByText(/sessões finalizadas não podem mais ser editadas/i),
    ).toBeInTheDocument();

    await user.click(
      screen.getByRole('button', { name: /confirmar finalização/i }),
    );

    expect(await screen.findByText('Concluída')).toBeInTheDocument();
    expect(screen.getByText(/concluída em/i)).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /finalizar sessão/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /concluir exercício/i }),
    ).not.toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/workout-sessions/ses-1/complete',
      expect.objectContaining({
        method: 'PATCH',
        body: JSON.stringify({ notes: 'Treino excelente' }),
      }),
    );
  });

  it('cancels session with inline confirmation and handles 422 without closing', async () => {
    setAccessToken('stu-jwt');
    let failOnce = true;

    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-sessions/ses-1/cancel') && init?.method === 'PATCH') {
        if (failOnce) {
          failOnce = false;
          return Promise.resolve(
            new Response(
              JSON.stringify({ status: 422, detail: 'Não foi possível cancelar.' }),
              { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
            ),
          );
        }
        return Promise.resolve(
          jsonResponse({
            ...sampleSession,
            status: 'CANCELLED',
            cancelledAt: '2026-12-22T13:05:00Z',
          }),
        );
      }
      if (url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(jsonResponse(sampleSession));
      }
      return Promise.resolve(jsonResponse(samplePrescribed));
    });

    const { user } = renderSessionPage();
    await user.type(
      await screen.findByLabelText(/observações finais/i),
      '   ',
    );
    await user.click(
      screen.getByRole('button', { name: /cancelar sessão/i }),
    );
    await user.click(
      screen.getByRole('button', { name: /confirmar cancelamento/i }),
    );

    expect(
      await screen.findByText('Não foi possível cancelar.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Em andamento')).toBeInTheDocument();

    await user.click(
      screen.getByRole('button', { name: /confirmar cancelamento/i }),
    );
    expect(await screen.findByText('Cancelada')).toBeInTheDocument();
    expect(screen.getByText(/cancelada em/i)).toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/workout-sessions/ses-1/cancel',
      expect.objectContaining({
        method: 'PATCH',
        body: JSON.stringify({}),
      }),
    );
  });

  it('clears session without /logout when completing session returns 401', async () => {
    setAccessToken('expired-jwt');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.endsWith('/workout-sessions/ses-1/complete') && init?.method === 'PATCH') {
        return Promise.resolve(
          new Response(JSON.stringify({ status: 401 }), { status: 401 }),
        );
      }
      if (url.endsWith('/workout-sessions/ses-1')) {
        return Promise.resolve(jsonResponse(sampleSession));
      }
      return Promise.resolve(jsonResponse(samplePrescribed));
    });

    const { user } = renderSessionPage();
    await user.click(
      await screen.findByRole('button', { name: /finalizar sessão/i }),
    );
    await user.click(
      screen.getByRole('button', { name: /confirmar finalização/i }),
    );

    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => expect(getAccessToken()).toBeNull());
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });
});
