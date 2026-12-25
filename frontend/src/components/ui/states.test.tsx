import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Link } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { Button } from './Button.tsx';
import { EmptyState } from './EmptyState.tsx';
import { ErrorState } from './ErrorState.tsx';
import { LoadingState } from './LoadingState.tsx';

describe('Async UI states (UX-05)', () => {
  it('renders LoadingState with status role, aria-live, and reduced-motion spinner', () => {
    const { container } = render(
      <LoadingState message="Carregando fichas..." />,
    );
    const status = screen.getByRole('status');
    expect(status).toHaveTextContent('Carregando fichas...');
    expect(status).toHaveAttribute('aria-live', 'polite');
    const svg = container.querySelector('svg');
    expect(svg).toHaveAttribute('aria-hidden', 'true');
    expect(svg?.getAttribute('class')).toContain('motion-reduce:animate-none');
  });

  it('renders LoadingState compact variant with default message', () => {
    render(<LoadingState variant="compact" />);
    const status = screen.getByRole('status');
    expect(status).toHaveTextContent('Carregando...');
    expect(status.className).not.toContain('shadow-sm');
  });

  it('renders ErrorState with alert role, optional title, solid border, and retry action', async () => {
    const onRetry = vi.fn();
    const user = userEvent.setup();
    render(
      <ErrorState
        title="Falha ao carregar"
        message="Servidor indisponível."
        onRetry={onRetry}
      />,
    );

    const alert = screen.getByRole('alert');
    expect(alert).toHaveTextContent('Falha ao carregar');
    expect(alert).toHaveTextContent('Servidor indisponível.');

    const retry = screen.getByRole('button', { name: 'Tentar novamente' });
    expect(retry.className).toContain('min-h-11');
    expect(retry.className).toContain('border-danger');
    expect(retry.className).not.toContain('border-danger/40');
    expect(retry.className).toContain('focus-visible:ring-danger');
    await user.click(retry);
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it('renders ErrorState card without title using custom retryLabel and retryAriaLabel', () => {
    const onRetry = vi.fn();
    render(
      <ErrorState
        message="Tempo esgotado."
        onRetry={onRetry}
        retryLabel="Recarregar"
        retryAriaLabel="Recarregar lista de treinos"
      />,
    );

    expect(screen.getByRole('alert')).toHaveTextContent('Tempo esgotado.');
    expect(
      screen.getByRole('button', { name: 'Recarregar lista de treinos' }),
    ).toHaveTextContent('Recarregar');
  });

  it('renders ErrorState compact variant without retry button when omitted', () => {
    render(<ErrorState variant="compact" message="Erro temporário." />);
    expect(screen.getByRole('alert')).toHaveTextContent('Erro temporário.');
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('renders EmptyState with title, description, decorative icon, and optional button action', () => {
    render(
      <EmptyState
        title="Nenhum registro"
        description="Comece cadastrando o primeiro item."
        icon={<span>Icon</span>}
        action={<Button>Adicionar</Button>}
      />,
    );

    expect(
      screen.getByRole('heading', { level: 2, name: 'Nenhum registro' }),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Comece cadastrando o primeiro item.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Icon').parentElement).toHaveAttribute(
      'aria-hidden',
      'true',
    );
    expect(
      screen.getByRole('button', { name: 'Adicionar' }),
    ).toBeInTheDocument();
  });

  it('renders EmptyState with Link action and supports headingLevel h3', () => {
    render(
      <MemoryRouter>
        <EmptyState
          title="Sem ficha"
          headingLevel="h3"
          action={<Link to="/aluno">Voltar</Link>}
        />
      </MemoryRouter>,
    );

    expect(
      screen.getByRole('heading', { level: 3, name: 'Sem ficha' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Voltar' })).toHaveAttribute(
      'href',
      '/aluno',
    );
  });

  it('renders EmptyState compact variant with description only and no shadow card', () => {
    const { container } = render(
      <EmptyState
        variant="compact"
        description="Nenhuma divisão disponível."
      />,
    );

    expect(screen.getByText('Nenhuma divisão disponível.')).toBeInTheDocument();
    expect(screen.queryByRole('heading')).not.toBeInTheDocument();
    expect(container.firstElementChild?.className).not.toContain('shadow-sm');
  });
});
