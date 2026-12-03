import { useState } from 'react';
import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderWithUser } from './render';

function InteractiveProbe() {
  const [name, setName] = useState('');
  const [count, setCount] = useState(0);

  return (
    <div data-testid="cleanup-probe">
      <label htmlFor="athlete-name">Nome</label>
      <input
        id="athlete-name"
        value={name}
        onChange={(event) => setName(event.target.value)}
      />
      <button type="button" onClick={() => setCount((c) => c + 1)}>
        Confirmar ({count})
      </button>
      <span data-testid="probe-summary">
        {name}:{count}
      </span>
    </div>
  );
}

describe('Frontend test harness', () => {
  it('supports realistic keyboard and click interactions via renderWithUser', async () => {
    const { user } = renderWithUser(<InteractiveProbe />);

    await user.type(screen.getByLabelText('Nome'), 'Ana');
    await user.click(screen.getByRole('button', { name: /confirmar/i }));

    expect(screen.getByTestId('probe-summary')).toHaveTextContent('Ana:1');
  });

  it('cleans up rendered DOM automatically and provides matchMedia in jsdom', () => {
    expect(document.querySelector('[data-testid="cleanup-probe"]')).toBeNull();

    const mql = window.matchMedia('(max-width: 768px)');
    expect(mql.media).toBe('(max-width: 768px)');
    expect(mql.matches).toBe(false);
  });
});
