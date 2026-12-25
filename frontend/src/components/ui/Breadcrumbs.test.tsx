import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { Breadcrumbs } from './Breadcrumbs.tsx';

describe('Breadcrumbs (UX-03)', () => {
  it('renders accessible ordered list with links, aria-hidden separators, and current page marker', () => {
    render(
      <MemoryRouter>
        <Breadcrumbs
          items={[
            { label: 'Início', to: '/aluno' },
            { label: 'Seção' },
            { label: 'Treino A' },
          ]}
        />
      </MemoryRouter>,
    );

    const nav = screen.getByRole('navigation', {
      name: /caminho de navegação/i,
    });
    expect(nav.querySelector('ol')).not.toBeNull();
    expect(screen.getByRole('link', { name: 'Início' })).toHaveAttribute(
      'href',
      '/aluno',
    );
    const middle = screen.getByText('Seção');
    expect(middle).not.toHaveAttribute('aria-current');
    expect(middle.className).toContain('text-ink-muted');
    expect(screen.getByText('Treino A')).toHaveAttribute('aria-current', 'page');
    for (const sep of nav.querySelectorAll('[aria-hidden="true"]')) {
      expect(sep).toHaveTextContent('/');
    }
  });

  it('renders single item without separators and nothing when empty', () => {
    const single = render(
      <MemoryRouter>
        <Breadcrumbs items={[{ label: 'Início' }]} />
      </MemoryRouter>,
    );
    expect(single.container.querySelector('[aria-hidden="true"]')).toBeNull();
    expect(screen.getByText('Início')).toHaveAttribute('aria-current', 'page');
    single.unmount();

    const { container } = render(
      <MemoryRouter>
        <Breadcrumbs items={[]} />
      </MemoryRouter>,
    );
    expect(container.innerHTML).toBe('');
  });
});
