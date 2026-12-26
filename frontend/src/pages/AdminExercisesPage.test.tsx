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
    const user = userEvent.setup({ delay: null });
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
    const user = userEvent.setup({ delay: null });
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

  it('manages external YouTube/Vimeo video assets (EXE-08)', async () => {
    const user = userEvent.setup({ delay: null });
    const assets = [
      {
        id: 'va-1',
        exerciseId: 'ex-1',
        provider: 'YOUTUBE',
        externalVideoId: 'abc123XYZ',
        embedUrl: 'https://www.youtube.com/embed/abc123XYZ',
        externalUrl: 'https://www.youtube.com/watch?v=abc123XYZ',
        title: 'Ângulo frontal',
        durationSeconds: 75,
        primary: true,
        active: true,
        createdAt: '2026-12-26T10:00:00Z',
        updatedAt: '2026-12-26T10:00:00Z',
      },
    ];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(adminUser), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/exercises/ex-1/video-assets') && method === 'GET') {
        return new Response(JSON.stringify(assets), { status: 200 });
      }
      if (url.endsWith('/api/v1/admin/exercises/ex-1/video-assets') && method === 'POST') {
        const added = {
          id: 'va-2',
          exerciseId: 'ex-1',
          provider: 'VIMEO',
          externalVideoId: '987654321',
          embedUrl: 'https://player.vimeo.com/video/987654321',
          externalUrl: 'https://vimeo.com/987654321',
          title: 'Ângulo lateral',
          durationSeconds: 60,
          primary: false,
          active: true,
          createdAt: '2026-12-26T11:00:00Z',
          updatedAt: '2026-12-26T11:00:00Z',
        };
        assets.push(added);
        return new Response(JSON.stringify(added), { status: 201 });
      }
      if (
        url.endsWith('/api/v1/admin/exercises/ex-1/video-assets/va-2/primary') &&
        method === 'PATCH'
      ) {
        return new Response(JSON.stringify({ ...assets[1], primary: true }), {
          status: 200,
        });
      }
      if (
        url.endsWith('/api/v1/admin/exercises/ex-1/video-assets/va-2') &&
        method === 'DELETE'
      ) {
        return new Response(null, { status: 204 });
      }
      if (url.includes('/api/v1/admin/exercises') && method === 'GET') {
        return new Response(JSON.stringify([sampleExercise]), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    renderPage();
    expect(await screen.findByText('Supino Reto')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Vídeos externos' }));
    expect(await screen.findByText('Ângulo frontal')).toBeInTheDocument();

    await user.type(
      screen.getByLabelText(/url do vídeo \(youtube ou vimeo https\)/i),
      'https://vimeo.com/987654321',
    );
    await user.type(screen.getByLabelText(/título opcional/i), 'Ângulo lateral');
    await user.click(
      screen.getByRole('button', { name: /adicionar vídeo externo/i }),
    );
    expect(
      await screen.findByText(/Vídeo externo adicionado com sucesso/i),
    ).toBeInTheDocument();
    expect(await screen.findByText('Ângulo lateral')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /tornar .* principal/i }));
    expect(
      await screen.findByText(/Vídeo principal atualizado/i),
    ).toBeInTheDocument();

    const removeButtons = screen.getAllByRole('button', { name: /^remover/i });
    await user.click(removeButtons[1]);
    await user.click(screen.getByRole('button', { name: /confirmar remoção/i }));
    expect(
      await screen.findByText(/Vídeo removido do exercício/i),
    ).toBeInTheDocument();
  });
});
