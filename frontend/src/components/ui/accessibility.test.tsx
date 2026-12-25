import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../../auth/AuthContext.tsx';
import { setAccessToken } from '../../auth/storage.ts';
import type { AuthenticatedUser } from '../../auth/types.ts';
import { AccessDeniedPage } from '../../pages/AccessDeniedPage.tsx';
import { LoginPage } from '../../pages/LoginPage.tsx';
import { StudentHomePage } from '../../pages/StudentHomePage.tsx';
import { ExerciseVideoEmbed } from '../ExerciseVideoEmbed.tsx';
import { AdminLayout } from '../layouts/AdminLayout.tsx';
import { ProfessionalLayout } from '../layouts/ProfessionalLayout.tsx';
import { StudentLayout } from '../layouts/StudentLayout.tsx';
import { resolveDocumentTitle, RouteTitleUpdater } from '../RouteTitleUpdater.tsx';
import { SkipLink } from './SkipLink.tsx';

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

const studentUser: AuthenticatedUser = {
  id: 'u-stu',
  name: 'Ana Silva',
  email: 'ana@fit.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
  ],
};

describe('Accessibility and keyboard navigation (UX-07)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    document.title = 'FitManager';
    vi.restoreAllMocks();
  });

  it('activates SkipLink as first Tab stop and moves focus to #main-content without mutating hash', async () => {
    const user = userEvent.setup();
    render(
      <div>
        <SkipLink />
        <button type="button">Outro controle</button>
        <main id="main-content" tabIndex={-1}>
          <h1>Conteúdo</h1>
        </main>
      </div>,
    );

    await user.tab();
    const link = screen.getByRole('link', {
      name: /pular para o conteúdo principal/i,
    });
    expect(link).toHaveFocus();
    expect(link).toHaveAttribute('href', '#main-content');
    expect(link.className).toContain('sr-only');
    expect(link.className).toContain('focus:not-sr-only');

    await user.click(link);
    expect(screen.getByRole('main')).toHaveFocus();
    expect(window.location.hash).toBe('');
  });

  it('focuses SkipLink first in AdminLayout and targets main#main-content', async () => {
    setAccessToken('admin-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(adminUser), { status: 200 }),
    );
    const user = userEvent.setup();

    const { container } = render(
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
    await user.tab();
    const skip = screen.getByRole('link', {
      name: /pular para o conteúdo principal/i,
    });
    expect(skip).toHaveFocus();
    expect(container.querySelector('main#main-content')).toHaveAttribute(
      'tabindex',
      '-1',
    );
  });

  it('focuses SkipLink first in ProfessionalLayout and targets main#main-content', async () => {
    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(proUser), { status: 200 }),
    );
    const user = userEvent.setup();

    const { container } = render(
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
    await user.tab();
    const skip = screen.getByRole('link', {
      name: /pular para o conteúdo principal/i,
    });
    expect(skip).toHaveFocus();
    expect(container.querySelector('main#main-content')).toHaveAttribute(
      'tabindex',
      '-1',
    );
  });

  it('focuses SkipLink first in StudentLayout with real StudentHomePage #main-content landmark', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(new Response(JSON.stringify(studentUser), { status: 200 }));
      }
      if (url.endsWith('/students/me/workout-plan') || url.endsWith('/workout-sessions/active')) {
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      if (url.endsWith('/workout-sessions/frequency')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              from: '2026-11-25T00:00:00Z',
              to: '2026-12-25T00:00:00Z',
              inclusiveDays: 30,
              totalCompletedSessions: 0,
              distinctTrainingDays: 0,
              averageSessionsPerWeek: 0,
              currentStreakDays: 0,
              weeklyBreakdown: [],
            }),
            { status: 200 },
          ),
        );
      }
      if (url.includes('/notifications/unread-count')) {
        return Promise.resolve(new Response(JSON.stringify({ unreadCount: 0 }), { status: 200 }));
      }
      if (url.endsWith('/students/me')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              studentId: 'stu-1',
              membershipId: 'mem-1',
              userId: 'u-stu',
              academy: { academyId: 'a-1', name: 'Academia Alpha', active: true },
              registration: {
                name: 'Ana Silva',
                email: 'ana@fit.com',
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
              trainingGoal: null,
              experienceLevel: null,
              availability: null,
              generatedAt: '2026-12-25T12:00:00Z',
            }),
            { status: 200 },
          ),
        );
      }
      return Promise.resolve(
        new Response(JSON.stringify({ items: [], page: 0, size: 5, totalElements: 0, totalPages: 0 }), { status: 200 }),
      );
    });
    const user = userEvent.setup();

    const { container } = render(
      <MemoryRouter initialEntries={['/aluno']}>
        <AuthProvider>
          <Routes>
            <Route element={<StudentLayout />}>
              <Route path="/aluno" element={<StudentHomePage />} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    await screen.findByRole('heading', { name: /olá, ana/i });
    await user.tab();
    const skip = screen.getByRole('link', {
      name: /pular para o conteúdo principal/i,
    });
    expect(skip).toHaveFocus();
    expect(container.querySelector('main#main-content')).toHaveAttribute(
      'tabindex',
      '-1',
    );
  });

  it('sets #main-content tabIndex=-1 on LoginPage and AccessDeniedPage', async () => {
    const loginRender = render(
      <MemoryRouter initialEntries={['/login']}>
        <AuthProvider>
          <LoginPage />
        </AuthProvider>
      </MemoryRouter>,
    );
    await screen.findByRole('heading', { name: 'FitManager' });
    expect(
      loginRender.container.querySelector('main#main-content'),
    ).toHaveAttribute('tabindex', '-1');
    loginRender.unmount();

    const deniedRender = render(
      <MemoryRouter initialEntries={['/acesso-negado']}>
        <AuthProvider>
          <AccessDeniedPage />
        </AuthProvider>
      </MemoryRouter>,
    );
    expect(
      deniedRender.container.querySelector('main#main-content'),
    ).toHaveAttribute('tabindex', '-1');
    deniedRender.unmount();
  });

  it('updates document.title dynamically, normalizes trailing slashes, and announces client-side navigation', async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter initialEntries={['/login/']}>
        <RouteTitleUpdater />
        <Link to="/aluno/ficha/treinos/day-1">Ir para treino</Link>
      </MemoryRouter>,
    );
    const announcer = container.querySelector('[data-route-announcer="true"]');
    expect(announcer).toHaveAttribute('aria-live', 'polite');
    expect(announcer).toHaveAttribute('aria-atomic', 'true');
    expect(document.title).toBe('Entrar · FitManager');
    expect(announcer).toHaveTextContent('');

    await user.click(screen.getByRole('link', { name: 'Ir para treino' }));
    expect(document.title).toBe('Treino · FitManager');
    expect(announcer).toHaveTextContent('Treino · FitManager');

    expect(resolveDocumentTitle('/admin')).toBe('Administração · FitManager');
    expect(resolveDocumentTitle('/profissional')).toBe('Painel profissional · FitManager');
    expect(resolveDocumentTitle('/aluno/sessoes/ses-1')).toBe('Sessão de treino · FitManager');
    expect(resolveDocumentTitle('/aluno/avaliacoes/')).toBe('Avaliações físicas · FitManager');
    expect(resolveDocumentTitle('/aluno/notificacoes')).toBe('Notificações · FitManager');
    expect(resolveDocumentTitle('/aluno/lembretes')).toBe('Lembretes · FitManager');
    expect(resolveDocumentTitle('/desconhecido')).toBe('FitManager');
  });

  it('closes ExerciseVideoEmbed on Escape, restores focus to toggle button, and announces new tab cleanly', async () => {
    const user = userEvent.setup();
    render(
      <ExerciseVideoEmbed
        exerciseName="Supino reto"
        videoUrl="https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        elementId="video-ex-1"
      />,
    );

    const toggle = screen.getByRole('button', {
      name: /ver vídeo demonstrativo/i,
    });
    await user.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'true');

    const externalLink = screen.getByRole('link', {
      name: /abrir no youtube.*\(abre em nova aba\)/i,
    });
    expect(externalLink).toHaveAttribute('target', '_blank');
    expect(externalLink.className).toContain('focus-visible:outline-transparent');

    externalLink.focus();
    await user.keyboard('{Escape}');

    expect(toggle).toHaveAttribute('aria-expanded', 'false');
    expect(toggle).toHaveFocus();
    expect(screen.queryByRole('link', { name: /abrir no youtube/i })).not.toBeInTheDocument();
  });
});
