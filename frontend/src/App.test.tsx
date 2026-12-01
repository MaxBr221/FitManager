import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import App from './App';

describe('App', () => {
  it('renders the FitManager initial overview', () => {
    render(<App />);

    expect(
      screen.getByRole('heading', { name: /fitmanager/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/planejamento e acompanhamento de treinos/i),
    ).toBeInTheDocument();
  });
});
