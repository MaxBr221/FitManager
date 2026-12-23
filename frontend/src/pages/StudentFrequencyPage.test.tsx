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
import { StudentFrequencyPage } from './StudentFrequencyPage.tsx';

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

function currentUtcDateIso(dayOffset = 0, hour = 12): string {
  const now = new Date();
  return new Date(
    Date.UTC(
      now.getUTCFullYear(),
      now.getUTCMonth(),
      now.getUTCDate() + dayOffset,
      hour,
      0,
      0,
    ),
  ).toISOString();
}

function makeHistoryItem(id: string, startedAt: string) {
  return {
    id,
    studentId: 'stu-1',
    workoutPlanId: 'plan-1',
    workoutDayId: 'day-1',
    status: 'COMPLETED',
    startedAt,
    completedAt: startedAt,
    cancelledAt: null,
    notes: null,
    summary: {
      prescribedExercisesCount: 4,
      completedPrescribedExercisesCount: 4,
      skippedPrescribedExercisesCount: 0,
      extraExercisesCount: 0,
      completedSetsCount: 12,
      totalVolumeKg: 1200,
    },
  };
}

const sampleFrequency = {
  from: currentUtcDateIso(-29, 0),
  to: currentUtcDateIso(0, 23),
  inclusiveDays: 30,
  totalCompletedSessions: 3,
  distinctTrainingDays: 2,
  averageSessionsPerWeek: 0.7,
  currentStreakDays: 1,
  weeklyBreakdown: [
    {
      week: '2026-W51',
      weekStartDate: '2026-12-14',
      completedSessions: 2,
      distinctTrainingDays: 1,
    },
    {
      week: '2026-W52',
      weekStartDate: '2026-12-21',
      completedSessions: 1,
      distinctTrainingDays: 1,
    },
  ],
};

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderFrequencyPage() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/aluno/frequencia']}>
      <AuthProvider>
        <Routes>
          <Route path="/aluno" element={<h1>Painel Aluno</h1>} />
          <Route path="/aluno/historico" element={<h1>Histórico</h1>} />
          <Route
            path="/aluno/sessoes/:sessionId"
            element={<h1>Sessão aberta</h1>}
          />
          <Route
            path="/aluno/frequencia"
            element={<StudentFrequencyPage />}
          />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentFrequencyPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows loading state while fetching frequency and calendar data', async () => {
    setAccessToken('stu-jwt');
    let release!: () => void;
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return jsonResponse(singleStudent);
      await gate;
      if (url.includes('/frequency')) {
        return jsonResponse({
          ...sampleFrequency,
          totalCompletedSessions: 0,
          distinctTrainingDays: 0,
          averageSessionsPerWeek: 0,
          currentStreakDays: 0,
          weeklyBreakdown: [
            {
              week: '2026-W52',
              weekStartDate: '2026-12-21',
              completedSessions: 0,
              distinctTrainingDays: 0,
            },
          ],
        });
      }
      return jsonResponse({
        items: [],
        page: 0,
        size: 100,
        totalElements: 0,
        totalPages: 0,
      });
    });

    renderFrequencyPage();
    expect(
      await screen.findByText(/carregando calendário e frequência/i),
    ).toBeInTheDocument();

    release();
    expect(
      await screen.findByText(/nenhuma sessão concluída neste período/i),
    ).toBeInTheDocument();
  });

  it('renders KPIs, calendar day links (single and multiple), weekly bars and truncation notice', async () => {
    setAccessToken('stu-jwt');
    const todayIso = currentUtcDateIso(0, 10);
    const yesterdayMorning = currentUtcDateIso(-1, 9);
    const yesterdayEvening = currentUtcDateIso(-1, 18);

    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.includes('/frequency')) return Promise.resolve(jsonResponse(sampleFrequency));
      return Promise.resolve(
        jsonResponse({
          items: [
            makeHistoryItem('ses-today', todayIso),
            makeHistoryItem('ses-y1', yesterdayMorning),
            makeHistoryItem('ses-y2', yesterdayEvening),
          ],
          page: 0,
          size: 100,
          totalElements: 105,
          totalPages: 2,
        }),
      );
    });

    renderFrequencyPage();

    expect(await screen.findByText('0,7')).toBeInTheDocument();
    expect(screen.getByText('1 dia')).toBeInTheDocument();
    expect(screen.getByText('Semana de 14/12/2026')).toBeInTheDocument();
    expect(screen.getByText('2 sessões · 1 dia')).toBeInTheDocument();
    expect(
      screen.getByText(/exibindo as 3 sessões mais recentes/i),
    ).toBeInTheDocument();

    const singleDayLink = screen.getByRole('link', {
      name: /1 treino concluído/i,
    });
    expect(singleDayLink).toHaveAttribute('href', '/aluno/sessoes/ses-today');

    const multiDayLink = screen.getByRole('link', {
      name: /2 treinos concluídos/i,
    });
    expect(multiDayLink).toHaveAttribute('href', '/aluno/historico');
  });

  it('switches analysis window (30/60/90 days) and navigates between months', async () => {
    setAccessToken('stu-jwt');
    const frequencyUrls: string[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.includes('/frequency')) {
        frequencyUrls.push(url);
        return Promise.resolve(jsonResponse(sampleFrequency));
      }
      return Promise.resolve(
        jsonResponse({ items: [], page: 0, size: 100, totalElements: 0, totalPages: 0 }),
      );
    });

    const { user } = renderFrequencyPage();
    expect(await screen.findByText('0,7')).toBeInTheDocument();

    const monthHeading = screen.getByRole('heading', { level: 2, name: /202/i });
    const initialMonth = monthHeading.textContent;
    await user.click(screen.getByRole('button', { name: /mês anterior/i }));
    expect(monthHeading.textContent).not.toBe(initialMonth);
    await user.click(screen.getByRole('button', { name: /próximo mês/i }));
    expect(monthHeading.textContent).toBe(initialMonth);

    await user.click(screen.getByRole('button', { name: /últimos 90 dias/i }));
    await waitFor(() => {
      expect(frequencyUrls.length).toBeGreaterThanOrEqual(2);
    });
    const lastParams = new URL(frequencyUrls[frequencyUrls.length - 1])
      .searchParams;
    const fromMs = Date.parse(lastParams.get('from') ?? '');
    const toMs = Date.parse(lastParams.get('to') ?? '');
    expect(Math.round((toMs - fromMs) / 86_400_000)).toBe(90);
    expect(
      screen.getByRole('button', { name: /últimos 90 dias/i }),
    ).toHaveAttribute('aria-pressed', 'true');
  });

  it('shows error alert with retry and aborts prior fetch on academy switch', async () => {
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
      if (fail) {
        return Promise.resolve(
          new Response(
            JSON.stringify({ status: 500, detail: 'Falha na frequência.' }),
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      if (url.includes('/frequency')) return Promise.resolve(jsonResponse(sampleFrequency));
      return Promise.resolve(
        jsonResponse({ items: [], page: 0, size: 100, totalElements: 0, totalPages: 0 }),
      );
    });

    const { user } = renderFrequencyPage();
    expect(await screen.findByText('Falha na frequência.')).toBeInTheDocument();

    fail = false;
    await user.click(screen.getByRole('button', { name: /tentar novamente/i }));
    expect(await screen.findByText('0,7')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/academia ativa/i), 'a-2');
    expect(getSelectedAcademyId()).toBe('a-2');
    expect(alphaSignals.length).toBeGreaterThan(0);
    expect(alphaSignals.every((signal) => signal.aborted)).toBe(true);
  });

  it('clears session and redirects to /login without calling /logout on 401', async () => {
    setAccessToken('revoked-jwt');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      if (String(input).endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      return Promise.resolve(
        new Response(JSON.stringify({ status: 401 }), { status: 401 }),
      );
    });

    renderFrequencyPage();
    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => expect(getAccessToken()).toBeNull());
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });
});
