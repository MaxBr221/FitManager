import { screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext.tsx';
import { getAccessToken, setAccessToken } from '../auth/storage.ts';
import type { AuthenticatedUser } from '../auth/types.ts';
import { renderWithUser } from '../test/render.tsx';
import { StudentNotificationsPage } from './StudentNotificationsPage.tsx';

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

function renderNotificationsPage() {
  return renderWithUser(
    <MemoryRouter initialEntries={['/aluno/notificacoes']}>
      <AuthProvider>
        <Routes>
          <Route
            path="/aluno/notificacoes"
            element={<StudentNotificationsPage />}
          />
          <Route path="/aluno/ficha" element={<h1>Ficha do Aluno</h1>} />
          <Route path="/login" element={<h1>Tela de Login</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('StudentNotificationsPage', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows empty state when there are no notifications', async () => {
    setAccessToken('stu-jwt');
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudent));
      }
      if (url.endsWith('/notifications/unread-count')) {
        return Promise.resolve(jsonResponse({ unreadCount: 0 }));
      }
      return Promise.resolve(
        jsonResponse({
          items: [],
          page: 0,
          size: 10,
          totalElements: 0,
          totalPages: 0,
        }),
      );
    });

    renderNotificationsPage();
    expect(
      await screen.findByText(/você ainda não recebeu nenhuma notificação/i),
    ).toBeInTheDocument();
  });

  it('lists notifications, filters unread, marks single and hides workout link for non-plan reference', async () => {
    setAccessToken('stu-jwt');
    const calls: string[] = [];
    let isRead = false;

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      calls.push(`${init?.method ?? 'GET'} ${url}`);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudent));
      }
      if (url.endsWith('/notifications/unread-count')) {
        return Promise.resolve(jsonResponse({ unreadCount: isRead ? 0 : 1 }));
      }
      if (url.endsWith('/notifications/n-1/read')) {
        isRead = true;
        return Promise.resolve(
          jsonResponse({
            id: 'n-1',
            type: 'WORKOUT_PLAN_RELEASED',
            referenceType: 'WORKOUT_PLAN',
            referenceId: 'plan-1',
            title: 'Nova ficha liberada',
            message: 'Sua ficha foi liberada.',
            readAt: '2026-12-24T16:10:00Z',
            createdAt: '2026-12-24T16:00:00Z',
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({
          items: [
            {
              id: 'n-1',
              type: 'WORKOUT_PLAN_RELEASED',
              referenceType: 'WORKOUT_PLAN',
              referenceId: 'plan-1',
              title: 'Nova ficha liberada',
              message: 'Sua ficha foi liberada.',
              readAt: isRead ? '2026-12-24T16:10:00Z' : null,
              createdAt: '2026-12-24T16:00:00Z',
            },
            {
              id: 'n-2',
              type: 'WORKOUT_PLAN_UPDATED',
              referenceType: 'ASSESSMENT',
              referenceId: 'av-1',
              title: 'Aviso geral',
              message: 'Sem atalho de ficha.',
              readAt: '2026-12-24T15:00:00Z',
              createdAt: '2026-12-24T14:00:00Z',
            },
          ],
          page: 0,
          size: 10,
          totalElements: 2,
          totalPages: 1,
        }),
      );
    });

    const { user } = renderNotificationsPage();

    expect(await screen.findByText('Nova ficha liberada')).toBeInTheDocument();
    expect(screen.getByText('Nova')).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: /ver ficha/i })).toHaveLength(1);
    expect(screen.getByRole('link', { name: /ver ficha/i })).toHaveAttribute(
      'href',
      '/aluno/ficha',
    );

    await user.click(screen.getByRole('button', { name: 'Não lidas' }));
    await waitFor(() => {
      expect(calls.some((c) => c.includes('unreadOnly=true'))).toBe(true);
    });

    await user.click(screen.getByRole('button', { name: 'Marcar como lida' }));
    await waitFor(() => {
      expect(
        calls.some((c) => c.startsWith('PATCH ') && c.endsWith('/n-1/read')),
      ).toBe(true);
    });
    expect(
      await screen.findByText('Notificação marcada como lida.'),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByText('Nova')).not.toBeInTheDocument();
    });
  });

  it('enables mark-all when unread notifications live on another page and steps back from empty last page', async () => {
    setAccessToken('stu-jwt');
    let markAllCalled = false;
    let page1Marked = false;

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(singleStudent));
      }
      if (url.endsWith('/notifications/read-all') && init?.method === 'PATCH') {
        markAllCalled = true;
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      if (url.endsWith('/notifications/n-2/read') && init?.method === 'PATCH') {
        page1Marked = true;
        return Promise.resolve(
          jsonResponse({
            id: 'n-2',
            type: 'WORKOUT_PLAN_RELEASED',
            referenceType: 'WORKOUT_PLAN',
            referenceId: 'plan-2',
            title: 'Ficha p2',
            message: 'Msg p2',
            readAt: '2026-12-24T16:10:00Z',
            createdAt: '2026-12-24T16:00:00Z',
          }),
        );
      }
      if (url.endsWith('/notifications/unread-count')) {
        return Promise.resolve(
          jsonResponse({ unreadCount: markAllCalled ? 0 : page1Marked ? 1 : 2 }),
        );
      }
      if (url.includes('page=1')) {
        if (page1Marked) {
          return Promise.resolve(
            jsonResponse({
              items: [],
              page: 1,
              size: 10,
              totalElements: 1,
              totalPages: 1,
            }),
          );
        }
        return Promise.resolve(
          jsonResponse({
            items: [
              {
                id: 'n-2',
                type: 'WORKOUT_PLAN_RELEASED',
                referenceType: 'WORKOUT_PLAN',
                referenceId: 'plan-2',
                title: 'Ficha p2',
                message: 'Msg p2',
                readAt: null,
                createdAt: '2026-12-24T16:00:00Z',
              },
            ],
            page: 1,
            size: 10,
            totalElements: 2,
            totalPages: 2,
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({
          items: [
            {
              id: 'n-1',
              type: 'WORKOUT_PLAN_RELEASED',
              referenceType: 'WORKOUT_PLAN',
              referenceId: 'plan-1',
              title: 'Ficha p1 lida',
              message: 'Msg p1',
              readAt: '2026-12-24T15:00:00Z',
              createdAt: '2026-12-24T14:00:00Z',
            },
          ],
          page: 0,
          size: 10,
          totalElements: markAllCalled ? 1 : 2,
          totalPages: markAllCalled || page1Marked ? 1 : 2,
        }),
      );
    });

    const { user } = renderNotificationsPage();

    expect(await screen.findByText('Ficha p1 lida')).toBeInTheDocument();
    const markAllButton = screen.getByRole('button', {
      name: 'Marcar todas como lidas',
    });
    expect(markAllButton).toBeEnabled();

    await user.click(screen.getByRole('button', { name: /próxima/i }));
    expect(await screen.findByText('Ficha p2')).toBeInTheDocument();

    // Marcar último item da página 1 recua automaticamente para página 0
    await user.click(screen.getByRole('button', { name: 'Marcar como lida' }));
    expect(await screen.findByText('Ficha p1 lida')).toBeInTheDocument();

    await user.click(markAllButton);
    await waitFor(() => {
      expect(markAllCalled).toBe(true);
    });
    expect(
      await screen.findByText('Todas as notificações foram marcadas como lidas.'),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(markAllButton).toBeDisabled();
    });
  });

  it('shows load error with retry, shows mutation error, and reloads on academy switch', async () => {
    setAccessToken('stu-jwt');
    let failInitialLoad = true;
    const academyHeaders: string[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = String(input);
      const headers = new Headers(init?.headers);
      if (url.endsWith('/auth/me')) {
        return Promise.resolve(jsonResponse(multiAcademyStudent));
      }
      if (url.includes('/notifications')) {
        const academyId = headers.get('X-Academy-Id') ?? '';
        academyHeaders.push(academyId);
      }
      if (url.endsWith('/notifications/unread-count')) {
        return Promise.resolve(jsonResponse({ unreadCount: 1 }));
      }
      if (url.endsWith('/notifications/n-1/read')) {
        return Promise.resolve(
          jsonResponse({ detail: 'Falha ao atualizar notificação.' }, 500),
        );
      }
      if (failInitialLoad) {
        failInitialLoad = false;
        return Promise.resolve(
          jsonResponse({ detail: 'Erro temporário.' }, 500),
        );
      }
      const isBeta = headers.get('X-Academy-Id') === 'a-2';
      return Promise.resolve(
        jsonResponse({
          items: [
            {
              id: 'n-1',
              type: 'WORKOUT_PLAN_RELEASED',
              referenceType: 'WORKOUT_PLAN',
              referenceId: 'plan-1',
              title: isBeta ? 'Notificação Beta' : 'Notificação Alpha',
              message: 'Conteúdo',
              readAt: null,
              createdAt: '2026-12-24T16:00:00Z',
            },
          ],
          page: 0,
          size: 10,
          totalElements: 1,
          totalPages: 1,
        }),
      );
    });

    const { user } = renderNotificationsPage();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Erro temporário.',
    );
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(await screen.findByText('Notificação Alpha')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Marcar como lida' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Falha ao atualizar notificação.',
    );

    await user.selectOptions(screen.getByLabelText('Academia ativa'), 'a-2');
    expect(await screen.findByText('Notificação Beta')).toBeInTheDocument();
    expect(academyHeaders).toContain('a-2');
  });

  it('clears session and redirects to /login without calling /logout on 401', async () => {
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

    renderNotificationsPage();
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
