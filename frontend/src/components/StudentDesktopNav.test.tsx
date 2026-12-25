import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { StudentDesktopNav } from './StudentDesktopNav.tsx';

function renderAt(pathname: string) {
  return render(
    <MemoryRouter initialEntries={[pathname]}>
      <StudentDesktopNav />
    </MemoryRouter>,
  );
}

describe('StudentDesktopNav (UX-03)', () => {
  it('renders all 7 student navigation links with expected hrefs hidden on mobile', () => {
    renderAt('/aluno');
    const nav = screen.getByRole('navigation', {
      name: /menu da área do aluno/i,
    });
    expect(nav).toHaveClass('hidden', 'sm:block');
    expect(within(nav).getAllByRole('link')).toHaveLength(7);
    expect(within(nav).getByRole('link', { name: 'Início' })).toHaveAttribute(
      'href',
      '/aluno',
    );
    expect(within(nav).getByRole('link', { name: 'Ficha' })).toHaveAttribute(
      'href',
      '/aluno/ficha',
    );
    expect(
      within(nav).getByRole('link', { name: 'Histórico' }),
    ).toHaveAttribute('href', '/aluno/historico');
    expect(
      within(nav).getByRole('link', { name: 'Frequência' }),
    ).toHaveAttribute('href', '/aluno/frequencia');
    expect(
      within(nav).getByRole('link', { name: 'Avaliações' }),
    ).toHaveAttribute('href', '/aluno/avaliacoes');
    expect(
      within(nav).getByRole('link', { name: 'Notificações' }),
    ).toHaveAttribute('href', '/aluno/notificacoes');
    expect(
      within(nav).getByRole('link', { name: 'Lembretes' }),
    ).toHaveAttribute('href', '/aluno/lembretes');
    expect(within(nav).getByRole('link', { name: 'Início' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });

  it('highlights Ficha on workout day subroutes, Histórico on session subroutes, and avoids partial prefix matches', () => {
    const first = renderAt('/aluno/ficha/treinos/day-123');
    expect(screen.getByRole('link', { name: 'Ficha' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(screen.getByRole('link', { name: 'Início' })).not.toHaveAttribute(
      'aria-current',
    );
    first.unmount();

    const second = renderAt('/aluno/sessoes/session-456');
    expect(screen.getByRole('link', { name: 'Histórico' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    second.unmount();

    const third = renderAt('/aluno/avaliacoes');
    expect(screen.getByRole('link', { name: 'Avaliações' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    third.unmount();

    const fourth = renderAt('/aluno/notificacoes');
    expect(screen.getByRole('link', { name: 'Notificações' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    fourth.unmount();

    const fifth = renderAt('/aluno/lembretes');
    expect(screen.getByRole('link', { name: 'Lembretes' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    fifth.unmount();

    renderAt('/aluno/ficha-extra');
    for (const link of screen.getAllByRole('link')) {
      expect(link).not.toHaveAttribute('aria-current');
    }
  });
});
