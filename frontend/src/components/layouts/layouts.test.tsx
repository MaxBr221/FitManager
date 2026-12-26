import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../../auth/AuthContext.tsx';
import { getSelectedAcademyId, setAccessToken } from '../../auth/storage.ts';
import type { AuthenticatedUser } from '../../auth/types.ts';
import { AdminLayout } from './AdminLayout.tsx';
import { ProfessionalLayout } from './ProfessionalLayout.tsx';
import { StudentLayout } from './StudentLayout.tsx';

const adminUser: AuthenticatedUser = {
  id: 'u-admin',
  name: 'Admin Plataforma',
  email: 'admin@fit.com',
  platformAdmin: true,
  memberships: [],
};

const multiProUser: AuthenticatedUser = {
  id: 'u-pro',
  name: 'Carla Pro',
  email: 'carla@fit.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'PROFESSIONAL' },
    { academyId: 'a-2', academyName: 'Academia Beta', role: 'PROFESSIONAL' },
  ],
};

describe('Role layouts (UX-02)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('renders AdminLayout strictly global even when user has memberships and logs out cleanly', async () => {
    setAccessToken('admin-jwt');
    const adminWithMemberships: AuthenticatedUser = {
      ...adminUser,
      memberships: [
        { academyId: 'a-1', academyName: 'Academia Alpha', role: 'PROFESSIONAL' },
      ],
    };
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify(adminWithMemberships), { status: 200 }),
      )
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    const user = userEvent.setup();

    const { container } = render(
      <MemoryRouter initialEntries={['/admin']}>
        <AuthProvider>
          <Routes>
            <Route path="/login" element={<h1>Tela de Login</h1>} />
            <Route element={<AdminLayout />}>
              <Route path="/admin" element={<h1>Conteúdo Admin</h1>} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    expect(
      await screen.findByRole('heading', { name: 'Conteúdo Admin' }),
    ).toBeInTheDocument();
    expect(container.querySelector('[data-layout="admin"]')).not.toBeNull();
    expect(screen.queryByLabelText(/academia ativa/i)).not.toBeInTheDocument();
    expect(screen.queryByText('Academia Alpha')).not.toBeInTheDocument();
    expect(screen.getByText('Governança global')).toBeInTheDocument();
    expect(screen.getByText('FitManager').className).toContain('text-white');
    expect(screen.getByRole('link', { name: 'Visão geral' })).toHaveAttribute('href', '/admin');
    expect(screen.getByRole('link', { name: 'Academias' })).toHaveAttribute('href', '/admin/academias');
    expect(screen.getByRole('link', { name: 'Planos' })).toHaveAttribute('href', '/admin/planos');
    expect(screen.getByRole('link', { name: 'Assinaturas' })).toHaveAttribute('href', '/admin/assinaturas');
    expect(screen.getByRole('link', { name: 'Biblioteca padrão' })).toHaveAttribute('href', '/admin/exercicios');
    expect(screen.getByRole('link', { name: 'Contas e auditoria' })).toHaveAttribute('href', '/admin/contas');

    await user.click(screen.getByRole('button', { name: /sair/i }));
    expect(
      await screen.findByRole('heading', { name: 'Tela de Login' }),
    ).toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalledTimes(2);
  });

  it('renders single academy label without select in ProfessionalLayout', async () => {
    setAccessToken('single-pro-jwt');
    const singleProUser: AuthenticatedUser = {
      ...multiProUser,
      memberships: [multiProUser.memberships[0]],
    };
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(singleProUser), { status: 200 }),
    );

    render(
      <MemoryRouter initialEntries={['/profissional']}>
        <AuthProvider>
          <Routes>
            <Route element={<ProfessionalLayout />}>
              <Route path="/profissional" element={<h1>Conteúdo Pro</h1>} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    expect(
      await screen.findByRole('heading', { name: 'Conteúdo Pro' }),
    ).toBeInTheDocument();
    expect(screen.queryByLabelText(/academia ativa/i)).not.toBeInTheDocument();
    expect(screen.getByText('Academia Alpha')).toBeInTheDocument();
  });

  it('renders ProfessionalLayout with emerald badge and switches active academy', async () => {
    setAccessToken('pro-jwt');
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify(multiProUser), { status: 200 }),
    );
    const user = userEvent.setup();

    const { container } = render(
      <MemoryRouter initialEntries={['/profissional']}>
        <AuthProvider>
          <Routes>
            <Route element={<ProfessionalLayout />}>
              <Route path="/profissional" element={<h1>Conteúdo Pro</h1>} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    expect(
      await screen.findByRole('heading', { name: 'Conteúdo Pro' }),
    ).toBeInTheDocument();
    expect(
      container.querySelector('[data-layout="professional"]'),
    ).not.toBeNull();
    expect(screen.getByText('Profissional')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Painel' })).toHaveAttribute('href', '/profissional');
    expect(screen.getByRole('link', { name: 'Alunos' })).toHaveAttribute('href', '/profissional/alunos');
    expect(screen.getByRole('link', { name: 'Fichas' })).toHaveAttribute('href', '/profissional/fichas');
    expect(screen.getByRole('link', { name: 'Exercícios' })).toHaveAttribute('href', '/profissional/exercicios');
    expect(screen.getByRole('link', { name: 'Avaliações' })).toHaveAttribute('href', '/profissional/avaliacoes');
    expect(screen.getByRole('link', { name: 'Solicitações' })).toHaveAttribute('href', '/profissional/solicitacoes');

    const select = screen.getByLabelText(/academia ativa/i);
    await user.selectOptions(select, 'a-2');
    await waitFor(() => {
      expect(getSelectedAcademyId()).toBe('a-2');
    });
  });

  it('renders StudentLayout as lightweight wrapper without duplicate controls', () => {
    const { container } = render(
      <MemoryRouter initialEntries={['/aluno']}>
        <Routes>
          <Route element={<StudentLayout />}>
            <Route path="/aluno" element={<h1>Conteúdo Aluno</h1>} />
          </Route>
        </Routes>
      </MemoryRouter>,
    );

    expect(
      screen.getByRole('heading', { name: 'Conteúdo Aluno' }),
    ).toBeInTheDocument();
    expect(container.querySelector('[data-layout="student"]')).not.toBeNull();
    expect(screen.queryByRole('button', { name: /sair/i })).not.toBeInTheDocument();
  });
});
