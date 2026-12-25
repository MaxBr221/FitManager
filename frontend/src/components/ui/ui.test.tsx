import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { Badge } from './Badge.tsx';
import { Button, buttonClasses } from './Button.tsx';

describe('UI primitives', () => {
  it('renders Button with safe default type="button", solid focus ring and mobile touch target', () => {
    render(<Button>Entrar</Button>);
    const button = screen.getByRole('button', { name: 'Entrar' });
    expect(button).toHaveAttribute('type', 'button');
    expect(button.className).toContain('bg-brand');
    expect(button.className).toContain('focus-visible:ring-brand');
    expect(button.className).toContain('min-h-11');
  });

  it('supports danger, ghost, fullWidth, disabled and sm mobile-first sizing', () => {
    const { rerender } = render(
      <Button variant="danger" size="sm" fullWidth disabled>
        Excluir
      </Button>,
    );
    const dangerBtn = screen.getByRole('button', { name: 'Excluir' });
    expect(dangerBtn).toBeDisabled();
    expect(dangerBtn.className).toContain('bg-danger');
    expect(dangerBtn.className).toContain('w-full');
    expect(dangerBtn.className).toContain('min-h-11');
    expect(dangerBtn.className).toContain('sm:min-h-9');

    rerender(<Button variant="ghost">Cancelar</Button>);
    expect(screen.getByRole('button', { name: 'Cancelar' }).className).toContain(
      'text-ink-muted',
    );
  });

  it('supports variant classes via buttonClasses helper for links', () => {
    const classes = buttonClasses('secondary', 'sm', 'shrink-0');
    expect(classes).toContain('border-border-strong');
    expect(classes).toContain('shrink-0');
  });

  it('renders all semantic Badge variants', () => {
    const { rerender } = render(<Badge variant="brand">Profissional</Badge>);
    expect(screen.getByText('Profissional').className).toContain('bg-brand-soft');

    rerender(<Badge variant="success">Concluído</Badge>);
    expect(screen.getByText('Concluído').className).toContain('bg-success-bg');

    rerender(<Badge variant="warning">Atenção</Badge>);
    expect(screen.getByText('Atenção').className).toContain('bg-warning-bg');

    rerender(<Badge variant="neutral">Rascunho</Badge>);
    expect(screen.getByText('Rascunho').className).toContain('bg-surface-subtle');

    rerender(<Badge variant="danger">Erro</Badge>);
    expect(screen.getByText('Erro').className).toContain('bg-danger-bg');
  });
});
