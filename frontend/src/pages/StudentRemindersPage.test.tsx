import { screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { getAccessToken, setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import type { ReminderResponse } from '../student/types.ts';
import { renderWithUser } from '../test/render.tsx';
import { StudentRemindersPage } from './StudentRemindersPage.tsx';

const singleStudent: AuthenticatedUser = {
  id: 'u-1',
  name: 'Ana Silva',
  email: 'ana@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
  ],
};

const multiAcademyStudent: AuthenticatedUser = {
  ...singleStudent,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' },
    { academyId: 'a-2', academyName: 'Academia Beta', role: 'STUDENT' },
  ],
};

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderRemindersPage() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/aluno/lembretes']}>
      <AuthProvider>
        <Routes>
          <Route path="/aluno/lembretes" element={<StudentRemindersPage />} />
          <Route
            path="/aluno/notificacoes"
            element={<h1>Notificações</h1>}
          />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentRemindersPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows empty state and handles load error with retry and academy switch', async () => {
    setAccessToken('stu-jwt');
    let failFirst = true;
    const academyHeaders: string[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      const headers = new Headers(init?.headers);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(multiAcademyStudent));
      }
      if (url.endsWith('/reminders')) {
        academyHeaders.push(headers.get('X-Academy-Id') ?? '');
        if (failFirst) {
          failFirst = false;
          return Promise.resolve(
            jsonResponse({ detail: 'Falha ao carregar.' }, 500),
          );
        }
        return Promise.resolve(jsonResponse([]));
      }
      return Promise.resolve(jsonResponse([]));
    });

    const { user } = renderRemindersPage();
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Falha ao carregar.',
    );

    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(
      await screen.findByText(/você ainda não configurou nenhum lembrete/i),
    ).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Academia ativa'), 'a-2');
    await waitFor(() => {
      expect(academyHeaders).toContain('a-2');
    });
  });

  it('creates, pauses, resumes, edits, cancels edit and deletes a reminder with inline confirmation', async () => {
    setAccessToken('stu-jwt');
    let putCalled = false;
    let reminders: ReminderResponse[] = [
      {
        id: 'r-1',
        title: 'Treino matinal',
        message: 'Hora de treinar!',
        daysOfWeek: ['MONDAY', 'WEDNESDAY'],
        timeOfDay: '07:30',
        timezone: 'America/Sao_Paulo',
        enabled: true,
        sendEmail: true,
        nextTriggerAt: '2026-12-28T10:30:00Z',
        lastTriggeredAt: null,
        createdAt: '2026-12-24T12:00:00Z',
        updatedAt: '2026-12-24T12:00:00Z',
      },
    ];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudent));
      }
      if (url.endsWith('/reminders') && method === 'POST') {
        const body = JSON.parse(String(init?.body));
        const created = {
          id: 'r-2',
          ...body,
          enabled: true,
          nextTriggerAt: '2026-12-29T11:00:00Z',
          lastTriggeredAt: null,
          createdAt: '2026-12-24T12:05:00Z',
          updatedAt: '2026-12-24T12:05:00Z',
        };
        reminders = [created, ...reminders];
        return Promise.resolve(jsonResponse(created, 201));
      }
      if (url.endsWith('/reminders/r-1') && method === 'PUT') {
        putCalled = true;
        const body = JSON.parse(String(init?.body));
        reminders = reminders.map((r) =>
          r.id === 'r-1' ? { ...r, ...body } : r,
        );
        return Promise.resolve(jsonResponse(reminders.find((r) => r.id === 'r-1')));
      }
      if (url.endsWith('/reminders/r-1/toggle') && method === 'PATCH') {
        const body = JSON.parse(String(init?.body));
        reminders = reminders.map((r) =>
          r.id === 'r-1'
            ? {
                ...r,
                enabled: body.enabled,
                nextTriggerAt: body.enabled ? '2026-12-28T10:30:00Z' : null,
              }
            : r,
        );
        return Promise.resolve(jsonResponse(reminders.find((r) => r.id === 'r-1')));
      }
      if (url.endsWith('/reminders/r-1') && method === 'DELETE') {
        reminders = reminders.filter((r) => r.id !== 'r-1');
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      return Promise.resolve(jsonResponse(reminders));
    });

    const { user } = renderRemindersPage();
    expect(await screen.findByText('Treino matinal')).toBeInTheDocument();
    expect(screen.getByText('E-mail')).toBeInTheDocument();

    // Validação local
    await user.click(screen.getByRole('button', { name: 'Criar lembrete' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/título/i);

    // Alternância de dia da semana (aria-pressed)
    const tuesdayButton = screen.getByRole('button', { name: 'Terça-feira' });
    expect(tuesdayButton).toHaveAttribute('aria-pressed', 'false');
    await user.click(tuesdayButton);
    expect(tuesdayButton).toHaveAttribute('aria-pressed', 'true');

    // Criação
    await user.type(screen.getByLabelText('Título'), 'Beber água');
    await user.type(screen.getByLabelText('Mensagem'), 'Hidrate-se bem.');
    await user.click(screen.getByLabelText('Enviar também por e-mail'));
    await user.click(screen.getByRole('button', { name: 'Criar lembrete' }));
    expect(
      await screen.findByText('Lembrete criado com sucesso.'),
    ).toBeInTheDocument();
    expect(await screen.findByText('Beber água')).toBeInTheDocument();

    // Editar -> cancelar edição -> editar -> salvar alterações (PUT)
    const editButtons = screen.getAllByRole('button', { name: 'Editar' });
    await user.click(editButtons[1]);
    expect(screen.getByLabelText('Título')).toHaveFocus();
    await user.click(screen.getByRole('button', { name: 'Cancelar edição' }));
    expect(screen.getByRole('button', { name: 'Criar lembrete' })).toBeInTheDocument();

    await user.click(screen.getAllByRole('button', { name: 'Editar' })[1]);
    const titleInput = screen.getByLabelText('Título');
    await user.clear(titleInput);
    await user.type(titleInput, 'Treino atualizado');
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    await waitFor(() => {
      expect(putCalled).toBe(true);
    });
    expect(
      await screen.findByText('Lembrete atualizado com sucesso.'),
    ).toBeInTheDocument();
    expect(await screen.findByText('Treino atualizado')).toBeInTheDocument();

    // Pausar e retomar r-1
    await user.click(screen.getAllByRole('button', { name: 'Pausar' })[1]);
    expect(await screen.findByText('Lembrete pausado.')).toBeInTheDocument();
    expect(await screen.findByText('Pausado')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Ativar' }));
    expect(await screen.findByText('Lembrete ativado.')).toBeInTheDocument();

    // Excluir r-1 com confirmação inline
    const deleteButtons = screen.getAllByRole('button', { name: 'Excluir' });
    await user.click(deleteButtons[1]);
    await user.click(
      screen.getByRole('button', { name: 'Confirmar exclusão' }),
    );
    expect(await screen.findByText('Lembrete excluído.')).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByText('Treino atualizado')).not.toBeInTheDocument();
    });
  });

  it('clears session and redirects to /login on 401 without calling /logout', async () => {
    setAccessToken('expired-jwt');
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockImplementation((input) => {
        if (String(input).endsWith('/auth/me')) {
          return Promise.resolve(jsonResponse(singleStudent));
        }
        return Promise.resolve(
          new Response(JSON.stringify({ status: 401 }), { status: 401 }),
        );
      });

    renderRemindersPage();
    expect(
      await screen.findByRole('heading', { name: /tela de login/i }),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(getAccessToken()).toBeNull();
    });
    expect(
      fetchSpy.mock.calls.some(([url]) => String(url).endsWith('/auth/logout')),
    ).toBe(false);
  });
});
