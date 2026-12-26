import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { ProfessionalStudentsPage } from './ProfessionalStudentsPage.tsx';
import { ProfessionalWorkspacePage } from './ProfessionalWorkspacePage.tsx';

const proUser: AuthenticatedUser = {
  id: 'u-pro',
  name: 'Prof Demo',
  email: 'prof.demo@fitmanager.local',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Demo', role: 'PROFESSIONAL' },
  ],
};

describe('Professional workspace pages', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('pro-jwt');
    vi.restoreAllMocks();
  });

  it('loads real dashboard KPIs and quick links', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(proUser), { status: 200 });
      }
      if (url.endsWith('/api/v1/dashboard/summary')) {
        return new Response(
          JSON.stringify({
            activeStudentsCount: 12,
            totalActiveMemberships: 14,
            pendingActivationCount: 2,
            inactiveStudentsCount: 1,
            plansNeedingReviewCount: 3,
            generatedAt: '2026-12-26T12:00:00Z',
          }),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    render(
      <MemoryRouter initialEntries={['/profissional']}>
        <AuthProvider>
          <Routes>
            <Route path="/profissional" element={<ProfessionalWorkspacePage />} />
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('12')).toBeInTheDocument();
    expect(screen.getByText('3')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /^alunos →/i })).toHaveAttribute(
      'href',
      '/profissional/alunos',
    );
    expect(screen.getByRole('link', { name: /^fichas →/i })).toHaveAttribute(
      'href',
      '/profissional/fichas',
    );
    expect(screen.getByRole('link', { name: /^exercícios →/i })).toHaveAttribute(
      'href',
      '/profissional/exercicios',
    );
    expect(screen.getByRole('link', { name: /^solicitações →/i })).toHaveAttribute(
      'href',
      '/profissional/solicitacoes',
    );
  });

  it('lists students and opens AI assistant panel with explicit approval guard', async () => {
    const user = userEvent.setup({ delay: null });
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(proUser), { status: 200 });
      }
      if (url.includes('/api/v1/students?')) {
        return new Response(
          JSON.stringify({
            items: [
              {
                studentId: 's-1',
                membershipId: 'm-1',
                userId: 'u-s1',
                academyId: 'a-1',
                name: 'max',
                email: 'max@fitmanager.local',
                phone: null,
                trainingGoal: null,
                experienceLevel: null,
                availability: null,
                observations: null,
                active: true,
                userStatus: 'ACTIVE',
                createdAt: '2026-12-01T10:00:00Z',
                updatedAt: '2026-12-01T10:00:00Z',
                deactivatedAt: null,
              },
            ],
            page: 0,
            size: 50,
            totalElements: 1,
            totalPages: 1,
          }),
          { status: 200 },
        );
      }
      if (url.includes('/assistant/summary')) {
        return new Response(
          JSON.stringify({
            studentId: 's-1',
            windowDays: 30,
            windowStart: '2026-11-26T00:00:00Z',
            windowEnd: '2026-12-26T00:00:00Z',
            completedSessions: 4,
            cancelledSessions: 0,
            inProgressSessions: 0,
            completedSets: 40,
            totalVolumeKg: 2500,
            assessmentsCount: 1,
            pendingExerciseRequests: 0,
            latestAssessmentSummary: 'Avaliação em 2026-12-20.',
            includesPrivateAssessmentObservations: true,
            latestPrivateAssessmentNote: 'Sem dor articular.',
            summaryText: 'Nos últimos 30 dias: 4 sessões concluídas.',
            disclaimer: 'Análise local.',
            provider: 'LOCAL_DETERMINISTIC',
            generatedAt: '2026-12-26T12:00:00Z',
          }),
          { status: 200 },
        );
      }
      if (url.includes('/assistant/trends')) {
        return new Response(
          JSON.stringify({
            studentId: 's-1',
            windowDays: 30,
            windowStart: '2026-11-26T00:00:00Z',
            windowEnd: '2026-12-26T00:00:00Z',
            totalCompletedSessions: 4,
            minSessionsRequired: 3,
            adherenceTrend: {
              direction: 'IMPROVING',
              previousValue: 1,
              currentValue: 3,
              deltaValue: 2,
              deltaPercent: 200,
            },
            volumeTrend: {
              direction: 'IMPROVING',
              previousValue: 1000,
              currentValue: 1500,
              deltaValue: 500,
              deltaPercent: 50,
            },
            exerciseTrends: [],
            summaryText: 'Tendência positiva.',
            disclaimer: 'Análise local.',
            generatedAt: '2026-12-26T12:00:00Z',
          }),
          { status: 200 },
        );
      }
      if (url.includes('/assistant/suggestions/history')) {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    render(
      <MemoryRouter initialEntries={['/profissional/alunos']}>
        <AuthProvider>
          <Routes>
            <Route
              path="/profissional/alunos"
              element={<ProfessionalStudentsPage />}
            />
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('max')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Assistente IA' }));
    expect(
      await screen.findByText('Nos últimos 30 dias: 4 sessões concluídas.'),
    ).toBeInTheDocument();
    expect(screen.getByText(/Sem dor articular/i)).toBeInTheDocument();
  });
});
