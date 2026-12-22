import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ExecutedSetResponse } from '../student/types.ts';
import { renderWithUser } from '../test/render.tsx';
import { ExerciseSetsEditor } from './ExerciseSetsEditor.tsx';

const existingSet: ExecutedSetResponse = {
  id: 'set-1',
  setNumber: 1,
  performedReps: 10,
  performedLoadKg: 60,
  completed: true,
  notes: 'Controle bom',
  createdAt: '2026-12-22T12:00:00Z',
  updatedAt: '2026-12-22T12:00:00Z',
};

describe('ExerciseSetsEditor', () => {
  it('validates invalid inputs and adds a set parsing Brazilian comma decimal load', async () => {
    const onAddSet = vi.fn().mockResolvedValue(undefined);
    const { user } = renderWithUser(
      <ExerciseSetsEditor
        exerciseId="ee-1"
        sets={[]}
        editable={true}
        isBusy={false}
        onAddSet={onAddSet}
        onUpdateSet={vi.fn()}
        onDeleteSet={vi.fn()}
      />,
    );

    await user.type(screen.getByLabelText(/repetições/i), '-3');
    await user.click(screen.getByRole('button', { name: /adicionar série/i }));
    expect(screen.getByRole('alert')).toHaveTextContent(
      /inteiro maior ou igual a 0/i,
    );
    expect(onAddSet).not.toHaveBeenCalled();

    await user.clear(screen.getByLabelText(/repetições/i));
    await user.type(screen.getByLabelText(/repetições/i), '12');
    await user.type(screen.getByLabelText(/carga \(kg\)/i), '10000');
    await user.click(screen.getByRole('button', { name: /adicionar série/i }));
    expect(screen.getByRole('alert')).toHaveTextContent(/9999,99/);
    expect(onAddSet).not.toHaveBeenCalled();

    await user.clear(screen.getByLabelText(/carga \(kg\)/i));
    await user.type(screen.getByLabelText(/carga \(kg\)/i), '62,5');
    await user.type(screen.getByLabelText(/observações/i), 'Firme');
    await user.click(screen.getByRole('button', { name: /adicionar série/i }));

    expect(onAddSet).toHaveBeenCalledWith({
      performedReps: 12,
      performedLoadKg: 62.5,
      completed: true,
      notes: 'Firme',
    });
  });

  it('supports toggling completion, editing inline and removing an existing set', async () => {
    const onUpdateSet = vi.fn().mockResolvedValue(undefined);
    const onDeleteSet = vi.fn().mockResolvedValue(undefined);
    const { user } = renderWithUser(
      <ExerciseSetsEditor
        exerciseId="ee-1"
        sets={[existingSet]}
        editable={true}
        isBusy={false}
        onAddSet={vi.fn()}
        onUpdateSet={onUpdateSet}
        onDeleteSet={onDeleteSet}
      />,
    );

    await user.click(
      screen.getByRole('checkbox', {
        name: /marcar série 1 como concluída/i,
      }),
    );
    expect(onUpdateSet).toHaveBeenCalledWith('set-1', {
      performedReps: 10,
      performedLoadKg: 60,
      completed: false,
      notes: 'Controle bom',
    });

    await user.click(screen.getByRole('button', { name: /editar/i }));
    const editReps = screen.getAllByLabelText(/repetições/i)[0];
    await user.clear(editReps);
    await user.type(editReps, '8');
    await user.click(screen.getByRole('button', { name: /salvar/i }));
    expect(onUpdateSet).toHaveBeenLastCalledWith('set-1', {
      performedReps: 8,
      performedLoadKg: 60,
      completed: true,
      notes: 'Controle bom',
    });

    await user.click(screen.getByRole('button', { name: /remover/i }));
    expect(onDeleteSet).toHaveBeenCalledWith('set-1');
  });

  it('renders read-only list without editing controls when session is closed', () => {
    renderWithUser(
      <ExerciseSetsEditor
        exerciseId="ee-1"
        sets={[existingSet]}
        editable={false}
        isBusy={false}
        onAddSet={vi.fn()}
        onUpdateSet={vi.fn()}
        onDeleteSet={vi.fn()}
      />,
    );

    expect(screen.getByText('Série 1')).toBeInTheDocument();
    expect(screen.getByText('10 reps')).toBeInTheDocument();
    expect(screen.getByText('60 kg')).toBeInTheDocument();
    expect(screen.getByText('Concluída')).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /adicionar série/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /editar/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /remover/i }),
    ).not.toBeInTheDocument();
  });
});
