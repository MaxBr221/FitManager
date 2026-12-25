import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { SessionLoadingScreen } from './SessionLoadingScreen.tsx';

describe('SessionLoadingScreen', () => {
  it('renders brand mark and accessible LoadingState status', () => {
    render(<SessionLoadingScreen />);
    expect(screen.getByText('FitManager')).toBeInTheDocument();
    const status = screen.getByRole('status');
    expect(status).toHaveTextContent('Verificando sessão...');
    const main = status.closest('main');
    expect(main).toHaveAttribute('aria-busy', 'true');
  });
});
