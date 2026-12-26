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
import { StudentHistoryPage } from './StudentHistoryPage.tsx';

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

const page0 = {
  items: [
    {
      id: 'ses-1',
      studentId: 'stu-1',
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
    {
      id: 'ses-2',
      studentId: 'stu-1',
      workoutPlanId: null,
      workoutDayId: null,
      status: 'CANCELLED',
      startedAt: '2026-12-20T10:00:00Z',
      completedAt: null,
      cancelledAt: '2026-12-20T10:15:00Z',
      notes: null,
      summary: {
        prescribedExercisesCount: 0,
        completedPrescribedExercisesCount: 0,
        skippedPrescribedExercisesCount: 0,
        extraExercisesCount: 0,
        completedSetsCount: 1,
        totalVolumeKg: 40,
      },
    },
  ],
  page: 0,
  size: 10,
  totalElements: 12,
  totalPages: 2,
};

const page1 = {
  items: [
    {
      ...page0.items[0],
      id: 'ses-3',
      startedAt: '2026-12-10T10:00:00Z',
    },
  ],
  page: 1,
  size: 10,
  totalElements: 12,
  totalPages: 2,
};

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderHistoryPage() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/aluno/historico']}>
      <AuthProvider>
        <Routes>
          <Route path="/aluno" element={<h1>Painel Aluno</h1>} />
          <Route path="/aluno/historico" element={<StudentHistoryPage />} />
          <Route
            path="/aluno/sessoes/:sessionId"
            element={<h1>Detalhe da sessão</h1>}
          />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentHistoryPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows loading state while fetching history', async () => {
    setAccessToken('stu-jwt');
    let release!: () => void;
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      if (String(input).endsWith('/auth/me')) return jsonResponse(singleStudent);
      await gate;
      return jsonResponse({
        items: [],
        page: 0,
        size: 10,
        totalElements: 0,
        totalPages: 0,
      });
    });

    renderHistoryPage();
    expect(
      await screen.findByText(/carregando histórico de treinos/i),
    ).toBeInTheDocument();

    release();
    expect(
      await screen.findByText(/você ainda não registrou nenhuma sessão/i),
    ).toBeInTheDocument();
  });

  it('renders paginated sessions with links to details and navigates between pages', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.includes('page=1')) return Promise.resolve(jsonResponse(page1));
      return Promise.resolve(jsonResponse(page0));
    });

    const { user } = renderHistoryPage();

    expect(
      await screen.findByText(
        (_, el) =>
          el?.tagName === 'P' &&
          /12\s+sessões encontradas/i.test(el.textContent ?? ''),
      ),
    ).toBeInTheDocument();
    expect(screen.getByText('Concluída')).toBeInTheDocument();
    expect(screen.getByText('Sessão avulsa')).toBeInTheDocument();
    expect(screen.getByText(/1 série concluída/i)).toBeInTheDocument();
    expect(screen.getByText(/15 séries concluídas/i)).toBeInTheDocument();

    const detailLinks = screen.getAllByRole('link', { name: /ver detalhes/i });
    expect(detailLinks[0]).toHaveAttribute('href', '/aluno/sessoes/ses-1');
    expect(detailLinks[1]).toHaveAttribute('href', '/aluno/sessoes/ses-2');

    await user.click(screen.getByRole('button', { name: /próxima/i }));
    expect(await screen.findByText('Página 2 de 2')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /anterior/i }));
    expect(await screen.findByText('Página 1 de 2')).toBeInTheDocument();
  });

  it('validates inverted date range and applies/clears status and date filters', async () => {
    setAccessToken('stu-jwt');
    const seenUrls: string[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      seenUrls.push(url);
      return Promise.resolve(
        jsonResponse({
          items: [],
          page: 0,
          size: 10,
          totalElements: 0,
          totalPages: 0,
        }),
      );
    });

    const { user } = renderHistoryPage();
    expect(
      await screen.findByText(/você ainda não registrou nenhuma sessão/i),
    ).toBeInTheDocument();

    await user.type(screen.getByLabelText(/data inicial/i), '2026-12-20');
    await user.type(screen.getByLabelText(/data final/i), '2026-12-10');
    await user.click(screen.getByRole('button', { name: /aplicar filtros/i }));
    expect(screen.getByRole('alert')).toHaveTextContent(
      /data inicial não pode ser posterior/i,
    );

    await user.clear(screen.getByLabelText(/data final/i));
    await user.type(screen.getByLabelText(/data final/i), '2026-12-22');
    await user.selectOptions(screen.getByLabelText(/estado/i), 'COMPLETED');
    await user.click(screen.getByRole('button', { name: /aplicar filtros/i }));

    expect(
      await screen.findByText(/nenhuma sessão encontrada para os filtros/i),
    ).toBeInTheDocument();
    expect(
      seenUrls.some(
        (u) =>
          u.includes('status=COMPLETED') &&
          u.includes('from=2026-12-20T00%3A00%3A00Z') &&
          u.includes('to=2026-12-22T23%3A59%3A59.999Z'),
      ),
    ).toBe(true);

    await user.click(screen.getByRole('button', { name: /limpar/i }));
    expect(
      await screen.findByText(/você ainda não registrou nenhuma sessão/i),
    ).toBeInTheDocument();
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
            JSON.stringify({ status: 500, detail: 'Erro no histórico.' }),
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      return Promise.resolve(jsonResponse(page0));
    });

    const { user } = renderHistoryPage();
    expect(await screen.findByText('Erro no histórico.')).toBeInTheDocument();

    fail = false;
    await user.click(screen.getByRole('button', { name: /tentar novamente/i }));
    expect(
      await screen.findByText(
        (_, el) =>
          el?.tagName === 'P' &&
          /12\s+sessões encontradas/i.test(el.textContent ?? ''),
      ),
    ).toBeInTheDocument();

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

    renderHistoryPage();
    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => expect(getAccessToken()).toBeNull());
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });

  it('renders deterministic assistant summary card and switches window (IA-02)', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) return Promise.resolve(jsonResponse(singleStudent));
      if (url.includes('/assistant/summary?windowDays=7')) {
        return Promise.resolve(
          jsonResponse({
            studentId: 'stu-1',
            windowDays: 7,
            windowStart: '2026-12-19T00:00:00Z',
            windowEnd: '2026-12-26T00:00:00Z',
            completedSessions: 2,
            cancelledSessions: 0,
            inProgressSessions: 0,
            completedSets: 20,
            totalVolumeKg: 1200,
            assessmentsCount: 0,
            pendingExerciseRequests: 0,
            latestAssessmentSummary: null,
            includesPrivateAssessmentObservations: false,
            latestPrivateAssessmentNote: null,
            summaryText: 'Nos últimos 7 dias: 2 sessões concluídas.',
            disclaimer: 'Não substitui avaliação profissional ou médica.',
            provider: 'LOCAL_DETERMINISTIC',
            generatedAt: '2026-12-26T10:00:00Z',
          }),
        );
      }
      if (url.includes('/assistant/summary')) {
        return Promise.resolve(
          jsonResponse({
            studentId: 'stu-1',
            windowDays: 30,
            windowStart: '2026-11-26T00:00:00Z',
            windowEnd: '2026-12-26T00:00:00Z',
            completedSessions: 8,
            cancelledSessions: 1,
            inProgressSessions: 0,
            completedSets: 80,
            totalVolumeKg: 5400,
            assessmentsCount: 1,
            pendingExerciseRequests: 0,
            latestAssessmentSummary: 'Avaliação em 2026-12-20 (78.00 kg).',
            includesPrivateAssessmentObservations: false,
            latestPrivateAssessmentNote: null,
            summaryText: 'Nos últimos 30 dias: 8 sessões concluídas.',
            disclaimer: 'Não substitui avaliação profissional ou médica.',
            provider: 'LOCAL_DETERMINISTIC',
            generatedAt: '2026-12-26T10:00:00Z',
          }),
        );
      }
      return Promise.resolve(jsonResponse(page0));
    });

    const { user } = renderHistoryPage();
    expect(
      await screen.findByText('Nos últimos 30 dias: 8 sessões concluídas.'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '7d' }));
    expect(
      await screen.findByText('Nos últimos 7 dias: 2 sessões concluídas.'),
    ).toBeInTheDocument();
  });
});
