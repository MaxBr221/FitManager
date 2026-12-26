import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { AdminExercisesPage } from './AdminExercisesPage.tsx';

const adminUser: AuthenticatedUser = {
  id: 'u-admin',
  name: 'Admin Global',
  email: 'admin@fit.com',
  platformAdmin: true,
  memberships: [],
};

const sampleExercise = {
  id: 'ex-1',
  name: 'Supino Reto',
  muscleGroup: 'CHEST',
  equipment: 'BARBELL',
  description: 'Execução controlada.',
  videoUrl: null,
  active: true,
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
  deactivatedAt: null,
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/admin/exercicios']}>
      <AuthProvider>
        <Routes>
          <Route path="/admin/exercicios" element={<AdminExercisesPage />} />
          <Route path="/admin" element={<h1>Visão geral</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('AdminExercisesPage (SAAS-04)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('admin-jwt');
    vi.restoreAllMocks();
  });

  it('lists exercises, updates video URL, and deactivates with inline confirmation', async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/exercises') && method === 'GET') {
        return new Response(JSON.stringify([sampleExercise]), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/exercises/ex-1/video') && method === 'PATCH') {
        return new Response(
          JSON.stringify({
            ...sampleExercise,
            videoUrl: 'https://www.youtube.com/embed/abc123def45',
          }),
          { status: 200 },
        );
      }
      if (url.endsWith('/api/v1/admin/exercises/ex-1/deactivate') && method === 'PATCH') {
        return new Response(
          JSON.stringify({ ...sampleExercise, active: false }),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    expect(await screen.findByText('Supino Reto')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Vídeo' }));
    await user.type(
      screen.getByLabelText(/atualizar url do vídeo/i),
      'https://youtu.be/abc123def45',
    );
    await user.click(screen.getByRole('button', { name: /salvar vídeo/i }));
    expect(
      await screen.findByText(/Vídeo de "Supino Reto" atualizado/i),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Desativar' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar desativação' }));
    expect(
      await screen.findByText(/Exercício "Supino Reto" desativado/i),
    ).toBeInTheDocument();
  });

  it('filters exercises locally by search query', async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.includes('/api/v1/admin/exercises')) {
        return new Response(
          JSON.stringify([
            sampleExercise,
            {
              ...sampleExercise,
              id: 'ex-2',
              name: 'Prancha Abdominal',
              muscleGroup: 'CORE',
              equipment: 'BODYWEIGHT',
            },
          ]),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();
    expect(await screen.findByText('Prancha Abdominal')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/buscar exercício/i), 'prancha');
    expect(screen.getByText('Prancha Abdominal')).toBeInTheDocument();
    expect(screen.queryByText('Supino Reto')).not.toBeInTheDocument();
  });
});
