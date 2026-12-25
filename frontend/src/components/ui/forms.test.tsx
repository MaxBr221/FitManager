import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ApiError } from '../../auth/api.ts';
import { FormAlert } from './FormAlert.tsx';
import { FormField, inputClasses } from './FormField.tsx';
import {
  buildDescribedBy,
  extractFieldErrors,
  isValidEmail,
} from './formValidation.ts';

describe('Form validation helpers and primitives (UX-04)', () => {
  it('extracts field errors from RFC 9457 ProblemDetail ignoring malformed entries and prototype keys', () => {
    const error = new ApiError(400, 'Erro de validação', {
      status: 400,
      errors: [
        null as unknown as { field: string; message: string },
        { field: 'email', message: 'E-mail inválido.' },
        { field: 'email', message: 'Segunda mensagem ignorada.' },
        { field: 'password', message: 'Senha obrigatória.' },
        { field: '__proto__', message: 'Ignorado.' },
        { field: ' ', message: 'Sem campo.' },
        { field: 'emptyMsg', message: '   ' },
      ],
    });

    expect(extractFieldErrors(error)).toEqual({
      email: 'E-mail inválido.',
      password: 'Senha obrigatória.',
    });
    expect(extractFieldErrors(new ApiError(400, 'Sem errors'))).toEqual({});
    expect(
      extractFieldErrors(
        new ApiError(400, 'Inválido', {
          status: 400,
          errors: 'nope' as unknown as [],
        }),
      ),
    ).toEqual({});
    expect(extractFieldErrors(new Error('generic'))).toEqual({});
  });

  it('validates email format respecting the 254 character boundary and composes aria-describedby', () => {
    expect(isValidEmail('ana@academia.com')).toBe(true);
    expect(isValidEmail('invalido')).toBe(false);
    expect(isValidEmail('   ')).toBe(false);
    const exact254 = `${'a'.repeat(242)}@example.com`;
    expect(exact254).toHaveLength(254);
    expect(isValidEmail(exact254)).toBe(true);
    expect(isValidEmail(`a${exact254}`)).toBe(false);
    expect(buildDescribedBy(undefined, 'a-error', false, 'b-error')).toBe(
      'a-error b-error',
    );
    expect(buildDescribedBy(undefined, null, false)).toBeUndefined();
  });

  it('keeps hint visible alongside error, trims blank error, and renders accessible input classes', () => {
    const { rerender } = render(
      <FormField
        id="nome"
        label="Nome"
        hint="Como aparece na ficha"
        error="   "
        required
      >
        <input id="nome" className={inputClasses(false)} />
      </FormField>,
    );
    expect(screen.getByText('Como aparece na ficha')).toHaveAttribute(
      'id',
      'nome-hint',
    );
    expect(screen.getByText('*')).toHaveAttribute('aria-hidden', 'true');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    const input = screen.getByLabelText(/nome/i);
    expect(input.className).toContain('border-ink-subtle');
    expect(input.className).toContain('min-h-11');
    expect(input.className).toContain('text-base');
    expect(input.className).toContain('sm:text-sm');
    expect(input.className).toContain('focus-visible:ring-brand');
    expect(input.className).toContain('disabled:cursor-not-allowed');

    rerender(
      <FormField
        id="nome"
        label="Nome"
        hint="Como aparece na ficha"
        error="Nome obrigatório."
      >
        <input id="nome" className={inputClasses(true)} />
      </FormField>,
    );
    expect(screen.getByText('Como aparece na ficha')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Nome obrigatório.');
    expect(screen.getByRole('alert')).toHaveAttribute('id', 'nome-error');
    expect(screen.getByLabelText(/nome/i).className).toContain('border-danger');
  });

  it('renders FormAlert with div container and appropriate ARIA role by variant', () => {
    const { rerender } = render(
      <FormAlert>
        <ul>
          <li>Item 1</li>
        </ul>
      </FormAlert>,
    );
    expect(screen.getByRole('alert').tagName).toBe('DIV');

    rerender(<FormAlert variant="success">Salvo com sucesso.</FormAlert>);
    expect(screen.getByRole('status')).toHaveTextContent('Salvo com sucesso.');

    rerender(<FormAlert variant="info">Informação.</FormAlert>);
    expect(screen.getByRole('status')).toHaveTextContent('Informação.');
  });
});
