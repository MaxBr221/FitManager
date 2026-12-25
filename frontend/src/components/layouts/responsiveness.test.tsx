import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../../auth/AuthContext.tsx';
import { setAccessToken } from '../../auth/storage.ts';
import type { AuthenticatedUser } from '../../auth/types.ts';
import { AccessDeniedPage } from '../../pages/AccessDeniedPage.tsx';
import { LoginPage } from '../../pages/LoginPage.tsx';
import { StudentFrequencyPage } from '../../pages/StudentFrequencyPage.tsx';
import { AssessmentTrendChart } from '../AssessmentTrendChart.tsx';
import { AdminLayout } from './AdminLayout.tsx';
import { ProfessionalLayout } from './ProfessionalLayout.tsx';
import { StudentLayout } from './StudentLayout.tsx';

const adminUser: AuthenticatedUser = {
  id: 'u-admin',
  name: 'Admin',
  email: 'admin@fit.com',
  platformAdmin: true,
  memberships: [],
};

const proUser: AuthenticatedUser = {
  id: 'u-pro',
  name: 'Pro',
  email: 'pro@fit.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'PROFESSIONAL' },
  ],
};

describe('Responsiveness contracts (UX-06)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('mounts both StudentDesktopNav and StudentBottomNav persistently in StudentLayout with overflow-x-clip', () => {
    const { container } = render(
      <MemoryRouter initialEntries={['/aluno/ficha']}>
        <Routes>
          <Route element={<StudentLayout />}>
            <Route path="/aluno/ficha" element={<h1>Ficha</h1>} />
          </Route>
        </Routes>
      </MemoryRouter>,
    );

    const root = container.querySelector('[data-layout="student"]');
    expect(root).not.toBeNull();
    expect(root?.className).toContain('overflow-x-clip');

    const desktopNav = screen.getByRole('navigation', {
      name: /menu da área do aluno/i,
    });
    expect(desktopNav).toHaveClass('hidden', 'sm:block');

    const mobileNav = screen.getByRole('navigation', {
      name: /navegação da área do aluno/i,
    });
    expect(mobileNav).toHaveClass('sm:hidden');
    expect(mobileNav.className).toContain('safe-area-inset-bottom');
  });

  it('applies overflow-x-clip on AdminLayout and ProfessionalLayout root wrappers', async () => {
    setAccessToken('admin-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(adminUser), { status: 200 }),
    );

    const adminRender = render(
      <MemoryRouter initialEntries={['/admin']}>
        <AuthProvider>
          <Routes>
            <Route element={<AdminLayout />}>
              <Route path="/admin" element={<h1>Admin</h1>} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    await screen.findByRole('heading', { name: 'Admin' });
    expect(
      adminRender.container.querySelector('[data-layout="admin"]')?.className,
    ).toContain('overflow-x-clip');
    adminRender.unmount();

    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(proUser), { status: 200 }),
    );

    const proRender = render(
      <MemoryRouter initialEntries={['/profissional']}>
        <AuthProvider>
          <Routes>
            <Route element={<ProfessionalLayout />}>
              <Route path="/profissional" element={<h1>Pro</h1>} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    await screen.findByRole('heading', { name: 'Pro' });
    expect(
      proRender.container.querySelector('[data-layout="professional"]')
        ?.className,
    ).toContain('overflow-x-clip');
  });

  it('uses mobile-friendly p-6 sm:p-8 card padding on LoginPage and AccessDeniedPage', async () => {
    const loginRender = render(
      <MemoryRouter initialEntries={['/login']}>
        <AuthProvider>
          <LoginPage />
        </AuthProvider>
      </MemoryRouter>,
    );
    const loginCard = (await screen.findByRole('heading', { name: 'FitManager' })).closest('section');
    expect(loginCard).toHaveClass('p-6', 'sm:p-8');
    loginRender.unmount();

    const deniedRender = render(
      <MemoryRouter initialEntries={['/acesso-negado']}>
        <AuthProvider>
          <AccessDeniedPage />
        </AuthProvider>
      </MemoryRouter>,
    );
    const deniedCard = (await screen.findByRole('heading', { name: 'Acesso negado' })).closest('section');
    expect(deniedCard).toHaveClass('p-6', 'sm:p-8');
    deniedRender.unmount();
  });

  it('keeps AssessmentTrendChart SVG bounded to its container width', () => {
    render(
      <AssessmentTrendChart
        title="Peso"
        unit="kg"
        points={[
          { date: '2026-12-01', value: 80 },
          { date: '2026-12-15', value: 79 },
        ]}
      />,
    );
    const svg = screen.getByRole('img', { name: /peso/i });
    expect(svg).toHaveClass('w-full', 'max-w-full', 'h-auto', 'overflow-hidden');
  });

  it('renders a single StudentBottomNav inside StudentLayout and keeps min-h-11 calendar cells with safe-area padding', async () => {
    const studentUser: AuthenticatedUser = {
      id: 'u-stu',
      name: 'Ana',
      email: 'ana@fit.com',
      platformAdmin: false,
      memberships: [
        { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
      ],
    };
    const today = new Date().toISOString();
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(new Response(JSON.stringify(studentUser), { status: 200 }));
      }
      if (url.includes('/workout-sessions/frequency')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              from: today,
              to: today,
              inclusiveDays: 30,
              totalCompletedSessions: 1,
              distinctTrainingDays: 1,
              averageSessionsPerWeek: 0.2,
              currentStreakDays: 1,
              weeklyBreakdown: [],
            }),
            { status: 200 },
          ),
        );
      }
      return Promise.resolve(
        new Response(
          JSON.stringify({
            items: [
              {
                id: 'ses-1',
                studentId: 'stu-1',
                workoutPlanId: null,
                workoutDayId: null,
                status: 'COMPLETED',
                startedAt: today,
                completedAt: today,
                cancelledAt: null,
                notes: null,
                summary: {
                  prescribedExercisesCount: 0,
                  completedPrescribedExercisesCount: 0,
                  skippedPrescribedExercisesCount: 0,
                  extraExercisesCount: 0,
                  completedSetsCount: 0,
                  totalVolumeKg: null,
                },
              },
            ],
            page: 0,
            size: 100,
            totalElements: 1,
            totalPages: 1,
          }),
          { status: 200 },
        ),
      );
    });

    render(
      <MemoryRouter initialEntries={['/aluno/frequencia']}>
        <AuthProvider>
          <Routes>
            <Route element={<StudentLayout />}>
              <Route path="/aluno/frequencia" element={<StudentFrequencyPage />} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    const workoutDayLink = await screen.findByRole('link', {
      name: /1 treino concluído/i,
    });
    expect(workoutDayLink.className).toContain('min-h-11');
    expect(workoutDayLink.className).not.toMatch(/(?:^|\s)h-11(?:\s|$)/);

    expect(
      screen.getAllByRole('navigation', { name: /navegação da área do aluno/i }),
    ).toHaveLength(1);
    const main = workoutDayLink.closest('main');
    expect(main?.className).toContain('pb-[calc(5.5rem+env(safe-area-inset-bottom))]');
  });
});
