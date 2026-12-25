import { screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { getAccessToken, setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { renderWithUser } from '../test/render.tsx';
import { StudentAssessmentsPage } from './StudentAssessmentsPage.tsx';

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

const emptyMeasurements = {
  neckCm: null,
  chestCm: null,
  waistCm: null,
  abdomenCm: null,
  hipCm: null,
  rightArmCm: null,
  leftArmCm: null,
  rightThighCm: null,
  leftThighCm: null,
  rightCalfCm: null,
  leftCalfCm: null,
};

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderAssessmentsPage() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/aluno/avaliacoes']}>
      <AuthProvider>
        <Routes>
          <Route
            path="/aluno/avaliacoes"
            element={<StudentAssessmentsPage />}
          />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentAssessmentsPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows loading state and empty state when student has no assessments', async () => {
    setAccessToken('stu-jwt');
    let release!: () => void;
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return jsonResponse(singleStudent);
      }
      await gate;
      if (url.includes('/assessments/comparison')) {
        return jsonResponse({
          baseAssessmentId: null,
          baseAssessedOn: null,
          targetAssessmentId: null,
          targetAssessedOn: null,
          totalAssessments: 0,
          weightKg: null,
          heightCm: null,
          bodyFatPercent: null,
          measurements: emptyMeasurements,
          series: [],
        });
      }
      return jsonResponse({
        items: [],
        page: 0,
        size: 10,
        totalElements: 0,
        totalPages: 0,
      });
    });

    renderAssessmentsPage();
    expect(
      await screen.findByText(/carregando suas avaliações físicas/i),
    ).toBeInTheDocument();

    release();
    expect(
      await screen.findByText(/nenhuma avaliação registrada ainda/i),
    ).toBeInTheDocument();
  });

  it('renders comparison deltas, SVG trend charts, non-empty measurements and history', async () => {
    setAccessToken('stu-jwt');
    const a1 = {
      id: 'ava-1',
      assessedOn: '2026-11-01',
      weightKg: 80,
      heightCm: 176,
      bodyFatPercent: 20,
      measurements: { ...emptyMeasurements, waistCm: 90 },
      createdAt: '2026-11-01T10:00:00Z',
      updatedAt: '2026-11-01T10:00:00Z',
    };
    const a2 = {
      id: 'ava-2',
      assessedOn: '2026-12-01',
      weightKg: 76,
      heightCm: 176,
      bodyFatPercent: 17.5,
      measurements: { ...emptyMeasurements, waistCm: 85 },
      createdAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
    };

    const comparisonUrls: string[] = [];
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudent));
      }
      if (url.includes('/assessments/comparison')) {
        comparisonUrls.push(url);
        return Promise.resolve(
          jsonResponse({
            baseAssessmentId: 'ava-1',
            baseAssessedOn: '2026-11-01',
            targetAssessmentId: 'ava-2',
            targetAssessedOn: '2026-12-01',
            totalAssessments: 2,
            weightKg: { from: 80, to: 76, delta: -4, percentChange: -5 },
            heightCm: { from: 176, to: 176, delta: 0, percentChange: 0 },
            bodyFatPercent: {
              from: 20,
              to: 17.5,
              delta: -2.5,
              percentChange: -12.5,
            },
            measurements: {
              ...emptyMeasurements,
              waistCm: { from: 90, to: 85, delta: -5, percentChange: -5.56 },
            },
            series: [a1, a2],
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({
          items: [a2, a1],
          page: 0,
          size: 10,
          totalElements: 2,
          totalPages: 1,
        }),
      );
    });

    const { user } = renderAssessmentsPage();

    expect(
      await screen.findByRole('heading', { name: /comparativo de evolução/i }),
    ).toBeInTheDocument();
    expect(screen.getByText('-4 kg (-5%)')).toBeInTheDocument();
    expect(screen.getByText('-2,5% (-12,5%)')).toBeInTheDocument();
    expect(screen.getByText('Cintura')).toBeInTheDocument();
    expect(screen.getByText('-5 cm (-5,56%)')).toBeInTheDocument();
    expect(
      screen.getByRole('img', { name: /evolução do peso/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('img', { name: /evolução do % de gordura/i }),
    ).toBeInTheDocument();

    // Alterar seleção base envia baseId & targetId
    await user.selectOptions(
      screen.getByLabelText(/avaliação base/i),
      'ava-2',
    );
    await waitFor(() => {
      expect(
        comparisonUrls.some(
          (url) => url.includes('baseId=ava-2') && url.includes('targetId=ava-2'),
        ),
      ).toBe(true);
    });
  });

  it('shows recoverable error and aborts previous fetch on academy switch', async () => {
    setAccessToken('multi-jwt');
    let fail = true;
    const alphaSignals: AbortSignal[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(multiStudent));
      }
      const academyId = new Headers(init?.headers).get('X-Academy-Id');
      if (academyId === 'a-1' && init?.signal) {
        alphaSignals.push(init.signal);
      }
      if (fail && academyId === 'a-1') {
        return Promise.resolve(
          new Response(
            JSON.stringify({ status: 500, detail: 'Falha ao carregar dados.' }),
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      if (url.includes('/assessments/comparison')) {
        return Promise.resolve(
          jsonResponse({
            baseAssessmentId: null,
            baseAssessedOn: null,
            targetAssessmentId: null,
            targetAssessedOn: null,
            totalAssessments: 0,
            weightKg: null,
            heightCm: null,
            bodyFatPercent: null,
            measurements: emptyMeasurements,
            series: [],
          }),
        );
      }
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

    const { user } = renderAssessmentsPage();
    expect(
      (await screen.findAllByText('Falha ao carregar dados.')).length,
    ).toBeGreaterThanOrEqual(1);

    fail = false;
    for (const btn of screen.getAllByRole('button', {
      name: /tentar novamente/i,
    })) {
      await user.click(btn);
    }
    expect(
      await screen.findByText(/nenhuma avaliação registrada ainda/i),
    ).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/academia ativa/i), 'a-2');
    await waitFor(() => {
      expect(alphaSignals.some((signal) => signal.aborted)).toBe(true);
    });
  });

  it('clears session and redirects to /login without calling /logout on 401', async () => {
    setAccessToken('expired-jwt');
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockImplementation((input) => {
        if (String(input).endsWith('/auth/me')) {
          return Promise.resolve(jsonResponse(singleStudent));
        }
        return Promise.resolve(
          new Response(JSON.stringify({ status: 401 }), { status: 401 }),
        );
      });

    renderAssessmentsPage();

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

  it('handles zero-base percent, missing comparison side, single chart point and history pagination', async () => {
    setAccessToken('stu-jwt');
    const single = {
      id: 'ava-1',
      assessedOn: '2026-12-01',
      weightKg: 75,
      heightCm: null,
      bodyFatPercent: 18,
      measurements: emptyMeasurements,
      createdAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
    };
    const requestedPages: string[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudent));
      }
      if (url.includes('/assessments/comparison')) {
        return Promise.resolve(
          jsonResponse({
            baseAssessmentId: null,
            baseAssessedOn: null,
            targetAssessmentId: 'ava-1',
            targetAssessedOn: '2026-12-01',
            totalAssessments: 1,
            weightKg: { from: null, to: 75, delta: null, percentChange: null },
            heightCm: null,
            bodyFatPercent: { from: 0, to: 18, delta: 18, percentChange: null },
            measurements: emptyMeasurements,
            series: [single],
          }),
        );
      }
      requestedPages.push(url);
      return Promise.resolve(
        jsonResponse({
          items: [single],
          page: url.includes('page=1') ? 1 : 0,
          size: 10,
          totalElements: 11,
          totalPages: 2,
        }),
      );
    });

    const { user } = renderAssessmentsPage();

    expect((await screen.findAllByText('Sem comparação')).length).toBe(2);
    expect(screen.getByText('+18%')).toBeInTheDocument();
    expect(
      screen.getByRole('img', {
        name: /evolução do peso: 75 kg em 01\/12\/2026 \(1 registro\)/i,
      }),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /próxima/i }));
    await waitFor(() => {
      expect(requestedPages.some((u) => u.includes('page=1'))).toBe(true);
    });
  });
});
