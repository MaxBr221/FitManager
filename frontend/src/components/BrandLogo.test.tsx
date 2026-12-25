import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { BrandLogo } from './BrandLogo.tsx';

describe('BrandLogo', () => {
  it('renders decorative SVG icon without duplicating wordmark when omitted', () => {
    const { container } = render(<BrandLogo size="md" />);
    const svg = container.querySelector('svg');
    expect(svg).not.toBeNull();
    expect(svg).toHaveAttribute('aria-hidden', 'true');
    expect(screen.queryByText('FitManager')).not.toBeInTheDocument();
  });

  it('renders wordmark text when showWordmark is enabled', () => {
    render(<BrandLogo size="sm" showWordmark />);
    expect(screen.getByText('FitManager')).toBeInTheDocument();
  });
});
