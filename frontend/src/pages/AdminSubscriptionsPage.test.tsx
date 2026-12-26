import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { AdminSubscriptionsPage } from './AdminSubscriptionsPage.tsx';

const adminUser: AuthenticatedUser = {
  id: 'u-admin',
  name: 'Admin Global',
  email: 'admin@fit.com',
  platformAdmin: true,
  memberships: [],
};

const academy = {
  id: 'a-1',
  name: 'Academia Alpha',
  email: null,
  phone: null,
  address: null,
  active: true,
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
};

const plan = {
  id: 'p-1',
  code: 'PRO',
  name: 'Profissional',
  description: null,
  monthlyPriceBrl: 249.9,
  maxActiveStudents: 150,
  maxActiveProfessionals: 10,
  maxCustomExercises: 150,
  active: true,
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
};

const subscription = {
  id: 's-1',
  academyId: 'a-1',
  planId: 'p-1',
  status: 'PENDING_PAYMENT',
  gatewayProvider: 'NOOP_SANDBOX',
  externalSubscriptionId: 'sbx_123',
  checkoutUrl: null,
  amountBrl: 249.9,
  currentPeriodStart: null,
  currentPeriodEnd: null,
  pastDueSince: null,
  cancelledAt: null,
  cancellationReason: null,
  createdAt: '2026-12-25T10:00:00Z',
  updatedAt: '2026-12-25T10:00:00Z',
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/admin/assinaturas']}>
      <AuthProvider>
        <Routes>
          <Route path="/admin/assinaturas" element={<AdminSubscriptionsPage />} />
          <Route path="/admin" element={<h1>Visão geral</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('AdminSubscriptionsPage (SAAS-06 & SAAS-07)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('admin-jwt');
    vi.restoreAllMocks();
  });

  it('lists subscriptions, cancels with optional reason, and opens commercial reports tab', async () => {
    const user = userEvent.setup({ delay: null });
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/academies')) {
        return new Response(JSON.stringify([academy]), { status: 200 });
      }
      if (url.includes('/api/v1/admin/plans')) {
        return new Response(JSON.stringify([plan]), { status: 200 });
      }
      if (url.includes('/api/v1/admin/billing/reports/summary')) {
        return new Response(
          JSON.stringify({
            mrrBrl: 249.9,
            pastDueAmountBrl: 99.9,
            activeSubscriptions: 1,
            pendingPaymentSubscriptions: 0,
            pastDueSubscriptions: 1,
            cancelledSubscriptions: 0,
            expiredSubscriptions: 0,
            totalSubscriptions: 2,
            delinquencyRatePercent: 50,
            churnRatePercent: 0,
            byPlan: [
              {
                planId: 'p-1',
                planCode: 'PRO',
                planName: 'Profissional',
                activeCount: 1,
                pastDueCount: 0,
                mrrBrl: 249.9,
              },
            ],
            generatedAt: '2026-12-25T23:00:00Z',
          }),
          { status: 200 },
        );
      }
      if (url.includes('/api/v1/admin/subscriptions') && method === 'GET') {
        return new Response(
          JSON.stringify({
            items: [subscription],
            page: 0,
            size: 20,
            totalElements: 1,
            totalPages: 1,
          }),
          { status: 200 },
        );
      }
      if (url.endsWith('/api/v1/admin/subscriptions/s-1/cancel') && method === 'PATCH') {
        return new Response(
          JSON.stringify({
            ...subscription,
            status: 'CANCELLED',
            cancelledAt: '2026-12-25T12:00:00Z',
            cancellationReason: 'Sem uso',
          }),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    expect(await screen.findByText('NOOP_SANDBOX')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Cancelar' }));
    await user.type(screen.getByLabelText(/motivo do cancelamento/i), 'Sem uso');
    await user.click(screen.getByRole('button', { name: 'Confirmar cancelamento' }));
    expect(
      await screen.findByText(/cancelada\. Os dados da academia foram preservados/i),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Relatórios comerciais' }));
    expect(await screen.findByText('MRR ativo')).toBeInTheDocument();
    expect(screen.getByText('50,00%')).toBeInTheDocument();
    expect(screen.getByText('Receita por plano')).toBeInTheDocument();
  });
});
