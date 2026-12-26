import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { AdminAcademiesPage } from './AdminAcademiesPage.tsx';

const adminUser: AuthenticatedUser = {
  id: 'u-admin',
  name: 'Admin Global',
  email: 'admin@fit.com',
  platformAdmin: true,
  memberships: [],
};

const sampleAcademy = {
  id: 'acad-1',
  name: 'Academia Alpha',
  email: 'alpha@fit.com',
  phone: '11999990000',
  address: 'Rua A, 100',
  active: true,
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/admin/academias']}>
      <AuthProvider>
        <Routes>
          <Route path="/admin/academias" element={<AdminAcademiesPage />} />
          <Route path="/admin" element={<h1>Visão geral</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('AdminAcademiesPage (SAAS-04)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('admin-jwt');
    vi.restoreAllMocks();
  });

  it('lists academies, creates a new academy, and shows validation error on blank name', async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/academies') && method === 'GET') {
        return new Response(JSON.stringify([sampleAcademy]), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/academies') && method === 'POST') {
        return new Response(
          JSON.stringify({ ...sampleAcademy, id: 'acad-2', name: 'Academia Beta' }),
          { status: 201 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    expect(await screen.findByText('Academia Alpha')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /nova academia/i }));
    await user.click(screen.getByRole('button', { name: /cadastrar academia/i }));
    expect(
      await screen.findByText('Nome da academia é obrigatório.'),
    ).toBeInTheDocument();

    await user.type(screen.getByLabelText(/nome da academia/i), 'Academia Beta');
    await user.click(screen.getByRole('button', { name: /cadastrar academia/i }));

    expect(
      await screen.findByText(/Academia "Academia Beta" cadastrada com sucesso/i),
    ).toBeInTheDocument();
  });

  it('opens academy overview aggregates and links a professional showing ephemeral activationToken once', async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/academies') && method === 'GET') {
        return new Response(JSON.stringify([sampleAcademy]), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/academies/acad-1/plan-usage')) {
        return new Response(
          JSON.stringify({
            academyId: 'acad-1',
            plan: {
              id: 'p-1',
              code: 'STARTER',
              name: 'Starter',
              description: null,
              monthlyPriceBrl: 99.9,
              maxActiveStudents: 30,
              maxActiveProfessionals: 2,
              maxCustomExercises: 30,
              active: true,
              createdAt: '2026-12-01T10:00:00Z',
              updatedAt: '2026-12-01T10:00:00Z',
            },
            activeStudents: 12,
            activeProfessionals: 2,
            activeCustomExercises: 5,
            generatedAt: '2026-12-25T20:00:00Z',
          }),
          { status: 200 },
        );
      }
      if (url.includes('/api/v1/admin/plans')) {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/academies/acad-1/overview')) {
        return new Response(
          JSON.stringify({
            academy: sampleAcademy,
            professionals: { total: 2, active: 2, inactive: 0, pendingActivation: 0 },
            students: { total: 15, active: 12, inactive: 2, pendingActivation: 1 },
            generatedAt: '2026-12-25T20:00:00Z',
          }),
          { status: 200 },
        );
      }
      if (url.endsWith('/api/v1/admin/academies/acad-1/professionals') && method === 'GET') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/academies/acad-1/professionals') && method === 'POST') {
        return new Response(
          JSON.stringify({
            membershipId: 'm-1',
            userId: 'u-pro-1',
            academyId: 'acad-1',
            role: 'PROFESSIONAL',
            userStatus: 'PENDING_ACTIVATION',
            activationRequired: true,
            activationToken: 'INVITE-SECRET-123',
            expiresAt: '2026-12-27T20:00:00Z',
          }),
          { status: 201 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();
    expect(await screen.findByText('Academia Alpha')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Gerenciar' }));
    expect(await screen.findByText('Alunos (agregado)')).toBeInTheDocument();
    expect(screen.getByText('15')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Profissionais' }));
    await user.type(await screen.findByLabelText(/^nome/i), 'Carlos Silva');
    await user.type(screen.getByLabelText(/^e-mail/i), 'carlos@fit.com');
    await user.click(screen.getByRole('button', { name: /vincular profissional/i }));

    expect(await screen.findByText('INVITE-SECRET-123')).toBeInTheDocument();
    expect(
      screen.getByText(/este token não será exibido novamente/i),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Ocultar' }));
    await waitFor(() => {
      expect(screen.queryByText('INVITE-SECRET-123')).not.toBeInTheDocument();
    });
  });
});
