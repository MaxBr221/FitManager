import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { AdminUsersAuditPage } from './AdminUsersAuditPage.tsx';

const adminUser: AuthenticatedUser = {
  id: 'u-admin',
  name: 'Admin Global',
  email: 'admin@fit.com',
  platformAdmin: true,
  memberships: [],
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/admin/contas']}>
      <AuthProvider>
        <Routes>
          <Route path="/admin/contas" element={<AdminUsersAuditPage />} />
          <Route path="/admin" element={<h1>Visão geral</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('AdminUsersAuditPage (SAAS-04)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('admin-jwt');
    vi.restoreAllMocks();
  });

  it('protects self and pending accounts while allowing deactivation of active user', async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/users') && method === 'GET') {
        return new Response(
          JSON.stringify({
            items: [
              {
                id: 'u-admin',
                name: 'Admin Global',
                email: 'admin@fit.com',
                status: 'ACTIVE',
                platformAdmin: true,
                createdAt: '2026-12-01T10:00:00Z',
                updatedAt: '2026-12-01T10:00:00Z',
              },
              {
                id: 'u-pending',
                name: 'Pendente Teste',
                email: 'pendente@fit.com',
                status: 'PENDING_ACTIVATION',
                platformAdmin: false,
                createdAt: '2026-12-02T10:00:00Z',
                updatedAt: '2026-12-02T10:00:00Z',
              },
              {
                id: 'u-active',
                name: 'Ana Silva',
                email: 'ana@fit.com',
                status: 'ACTIVE',
                platformAdmin: false,
                createdAt: '2026-12-03T10:00:00Z',
                updatedAt: '2026-12-03T10:00:00Z',
              },
            ],
            page: 0,
            size: 20,
            totalElements: 3,
            totalPages: 1,
          }),
          { status: 200 },
        );
      }
      if (url.endsWith('/api/v1/admin/users/u-active/deactivate') && method === 'PATCH') {
        return new Response(
          JSON.stringify({
            id: 'u-active',
            name: 'Ana Silva',
            email: 'ana@fit.com',
            status: 'INACTIVE',
            platformAdmin: false,
            createdAt: '2026-12-03T10:00:00Z',
            updatedAt: '2026-12-25T20:00:00Z',
          }),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    expect(await screen.findByText('Sua conta')).toBeInTheDocument();
    expect(screen.getByText('Aguardando convite')).toBeInTheDocument();

    const deactivateButtons = screen.getAllByRole('button', { name: 'Desativar' });
    expect(deactivateButtons).toHaveLength(1);
    await user.click(deactivateButtons[0]);
    await user.click(screen.getByRole('button', { name: 'Confirmar desativação' }));

    expect(
      await screen.findByText(/Conta de "Ana Silva" desativada/i),
    ).toBeInTheDocument();
  });

  it('switches to global audit tab and filters by targetType', async () => {
    const user = userEvent.setup();
    const auditUrls: string[] = [];
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/users')) {
        return new Response(
          JSON.stringify({
            items: [],
            page: 0,
            size: 20,
            totalElements: 0,
            totalPages: 0,
          }),
          { status: 200 },
        );
      }
      if (url.includes('/api/v1/admin/academies')) {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      if (url.includes('/api/v1/admin/audit-events')) {
        auditUrls.push(url);
        return new Response(
          JSON.stringify({
            items: [
              {
                id: 'ev-1',
                occurredAt: '2026-12-25T19:00:00Z',
                actorUserId: 'u-admin-12345678',
                origin: 'PLATFORM_ADMIN',
                academyId: null,
                action: 'USER_DEACTIVATED',
                targetType: 'USER',
                targetId: 'u-target',
              },
            ],
            page: 0,
            size: 20,
            totalElements: 1,
            totalPages: 1,
          }),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    await user.click(await screen.findByRole('tab', { name: 'Auditoria global' }));
    const table = await screen.findByRole('table');
    expect(within(table).getByText('Conta desativada')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Recurso'), 'USER');
    expect(
      auditUrls.some((url) => url.includes('targetType=USER')),
    ).toBe(true);
  });
});
