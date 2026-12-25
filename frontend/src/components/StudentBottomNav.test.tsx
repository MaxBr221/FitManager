import { screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { renderWithUser } from '../test/render.tsx';
import { StudentBottomNav } from './StudentBottomNav.tsx';

function renderAt(pathname: string) {
  return renderWithUser(
    <MemoryRouter initialEntries={[pathname]}>
      <StudentBottomNav />
    </MemoryRouter>,
  );
}

describe('StudentBottomNav', () => {
  it('renders mobile bottom navigation links to the four main student sections', () => {
    renderAt('/aluno');

    const nav = screen.getByRole('navigation', {
      name: /navegação da área do aluno/i,
    });
    expect(nav).toHaveClass('sm:hidden');

    expect(screen.getByRole('link', { name: 'Início' })).toHaveAttribute(
      'href',
      '/aluno',
    );
    expect(screen.getByRole('link', { name: 'Ficha' })).toHaveAttribute(
      'href',
      '/aluno/ficha',
    );
    expect(screen.getByRole('link', { name: 'Histórico' })).toHaveAttribute(
      'href',
      '/aluno/historico',
    );
    expect(screen.getByRole('link', { name: 'Frequência' })).toHaveAttribute(
      'href',
      '/aluno/frequencia',
    );
  });

  it('marks Início as active only on exact /aluno route', () => {
    renderAt('/aluno');

    expect(screen.getByRole('link', { name: 'Início' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(screen.getByRole('link', { name: 'Ficha' })).not.toHaveAttribute(
      'aria-current',
    );
    expect(screen.getByRole('link', { name: 'Histórico' })).not.toHaveAttribute(
      'aria-current',
    );
    expect(
      screen.getByRole('link', { name: 'Frequência' }),
    ).not.toHaveAttribute('aria-current');
  });

  it('keeps Ficha active on nested workout day routes', () => {
    renderAt('/aluno/ficha/treinos/day-1');

    expect(screen.getByRole('link', { name: 'Ficha' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(screen.getByRole('link', { name: 'Início' })).not.toHaveAttribute(
      'aria-current',
    );
  });

  it('marks Histórico and Frequência active on their respective routes', () => {
    const historyRender = renderAt('/aluno/historico');
    expect(screen.getByRole('link', { name: 'Histórico' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    historyRender.unmount();

    renderAt('/aluno/frequencia');
    expect(screen.getByRole('link', { name: 'Frequência' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });

  it('keeps touch targets at least 44px tall and marks Histórico active on session detail route', () => {
    renderAt('/aluno/sessoes/ses-1');

    expect(screen.getByRole('link', { name: 'Histórico' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    for (const label of ['Início', 'Ficha', 'Frequência']) {
      expect(screen.getByRole('link', { name: label })).not.toHaveAttribute(
        'aria-current',
      );
    }
    for (const label of ['Início', 'Ficha', 'Histórico', 'Frequência']) {
      expect(screen.getByRole('link', { name: label })).toHaveClass('min-h-14');
    }
  });
});
