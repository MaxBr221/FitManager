import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { AdminPlansPage } from './AdminPlansPage.tsx';

const adminUser: AuthenticatedUser = {
  id: 'u-admin',
  name: 'Admin Global',
  email: 'admin@fit.com',
  platformAdmin: true,
  memberships: [],
};

const samplePlan = {
  id: 'p-1',
  code: 'STARTER',
  name: 'Starter',
  description: 'Para estúdios pequenos.',
  monthlyPriceBrl: 99.9,
  maxActiveStudents: 30,
  maxActiveProfessionals: 2,
  maxCustomExercises: 30,
  active: true,
  createdAt: '2026-12-25T10:00:00Z',
  updatedAt: '2026-12-25T10:00:00Z',
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/admin/planos']}>
      <AuthProvider>
        <Routes>
          <Route path="/admin/planos" element={<AdminPlansPage />} />
          <Route path="/admin" element={<h1>Visão geral</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('AdminPlansPage (SAAS-05)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('admin-jwt');
    vi.restoreAllMocks();
  });

  it('validates and creates a plan', async () => {
    const user = userEvent.setup({ delay: null });
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/plans') && method === 'GET') {
        return new Response(JSON.stringify([samplePlan]), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/plans') && method === 'POST') {
        return new Response(
          JSON.stringify({
            ...samplePlan,
            id: 'p-2',
            code: 'PRO',
            name: 'Profissional',
            monthlyPriceBrl: 249.9,
          }),
          { status: 201 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    expect(await screen.findByText('Starter')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /novo plano/i }));
    await user.click(screen.getByRole('button', { name: /cadastrar plano/i }));
    expect(
      await screen.findByText('Código do plano é obrigatório.'),
    ).toBeInTheDocument();

    await user.type(screen.getByLabelText(/código/i), 'pro');
    await user.type(screen.getByLabelText(/nome do plano/i), 'Profissional');
    await user.clear(screen.getByLabelText(/valor mensal/i));
    await user.type(screen.getByLabelText(/valor mensal/i), '249,90');
    await user.click(screen.getByRole('button', { name: /cadastrar plano/i }));
    expect(
      await screen.findByText(/Plano "Profissional" cadastrado com sucesso/i),
    ).toBeInTheDocument();
  });

  it('deactivates a plan with inline confirmation', async () => {
    const user = userEvent.setup({ delay: null });
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/plans') && method === 'GET') {
        return new Response(JSON.stringify([samplePlan]), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/plans/p-1/deactivate') && method === 'PATCH') {
        return new Response(
          JSON.stringify({ ...samplePlan, active: false }),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    expect(await screen.findByText('Starter')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Desativar' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar desativação' }));
    expect(
      await screen.findByText(/Plano "Starter" desativado/i),
    ).toBeInTheDocument();
  });
});
