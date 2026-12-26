import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { StudentExerciseRequestsPage } from './StudentExerciseRequestsPage.tsx';

const studentUser: AuthenticatedUser = {
  id: 'u-stu',
  name: 'Aluno Teste',
  email: 'aluno@fit.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
  ],
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/aluno/solicitacoes']}>
      <AuthProvider>
        <Routes>
          <Route
            path="/aluno/solicitacoes"
            element={<StudentExerciseRequestsPage />}
          />
          <Route path="/aluno/ficha" element={<h1>Ficha</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentExerciseRequestsPage (EXE-09)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('student-jwt');
    vi.restoreAllMocks();
  });

  it('validates form, sends request, and displays reviewed requests', async () => {
    const user = userEvent.setup({ delay: null });
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/api/v1/auth/me')) {
        return new Response(JSON.stringify(studentUser), { status: 200 });
      }
      if (url.includes('/api/v1/students/me/exercise-requests') && method === 'GET') {
        return new Response(
          JSON.stringify([
            {
              id: 'req-1',
              studentId: 's-1',
              currentExerciseId: null,
              requestType: 'ADD_EXERCISE',
              requestedExerciseName: 'Elevação Pélvica',
              reason: 'Foco em glúteos',
              status: 'APPROVED',
              reviewNote: 'Incluído no próximo ciclo.',
              reviewedAt: '2026-12-25T20:00:00Z',
              createdAt: '2026-12-25T18:00:00Z',
              updatedAt: '2026-12-25T20:00:00Z',
            },
          ]),
          { status: 200 },
        );
      }
      if (url.endsWith('/api/v1/students/me/exercise-requests') && method === 'POST') {
        return new Response(
          JSON.stringify({
            id: 'req-2',
            studentId: 's-1',
            currentExerciseId: null,
            requestType: 'REPLACE_EXERCISE',
            requestedExerciseName: 'Agachamento Goblet',
            reason: 'Desconforto na lombar',
            status: 'PENDING',
            reviewNote: null,
            reviewedAt: null,
            createdAt: '2026-12-25T21:00:00Z',
            updatedAt: '2026-12-25T21:00:00Z',
          }),
          { status: 201 },
        );
      }
      return new Response(null, { status: 404 });
    });

    renderPage();

    expect(await screen.findByText('Elevação Pélvica')).toBeInTheDocument();
    expect(screen.getByText(/Incluído no próximo ciclo/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /enviar solicitação/i }));
    expect(
      await screen.findByText('Informe o nome do exercício.'),
    ).toBeInTheDocument();

    await user.type(
      screen.getByLabelText(/nome do exercício desejado/i),
      'Agachamento Goblet',
    );
    await user.type(
      screen.getByLabelText(/motivo da solicitação/i),
      'Desconforto na lombar',
    );
    await user.click(screen.getByRole('button', { name: /enviar solicitação/i }));

    expect(
      await screen.findByText(/Solicitação enviada para análise/i),
    ).toBeInTheDocument();
    expect(screen.getByText('Agachamento Goblet')).toBeInTheDocument();
  });
});
