import type { ReactNode } from 'react';

/**
 * Classes padrão para `<input>`, `<select>` e `<textarea>` alinhadas a `UX-01`/`UX-04`.
 * Usa borda com contraste >= 3:1 (`border-ink-subtle`, `4.76:1` sobre branco) no estado padrão,
 * anel sólido no `focus-visible` (WCAG 1.4.11) e outline transparente compatível com `forced-colors`.
 */
export function inputClasses(hasError = false, className = ''): string {
  const borderClasses = hasError
    ? 'border-danger focus:border-danger focus-visible:ring-danger'
    : 'border-ink-subtle focus:border-brand focus-visible:ring-brand';

  return `mt-1 block min-h-11 w-full rounded-lg border bg-surface px-3 py-2 text-base text-ink shadow-sm transition focus-visible:ring-2 focus-visible:ring-offset-1 focus-visible:outline-2 focus-visible:outline-transparent disabled:cursor-not-allowed disabled:bg-surface-subtle disabled:text-ink-muted sm:text-sm ${borderClasses} ${className}`.trim();
}

export interface FormFieldProps {
  id: string;
  label: string;
  hint?: string;
  error?: string;
  required?: boolean;
  /** Permite suprimir `role="alert"` inline quando um `FormAlert` já anuncia o resumo. */
  announceError?: boolean;
  children: ReactNode;
  className?: string;
}

/**
 * Wrapper acessível para campos de formulário (UX-04), exibindo rótulo, dica opcional
 * e erro inline com IDs determinísticos (`${id}-hint` e `${id}-error`).
 * O caller deve repassar `id`, `aria-invalid` e `aria-describedby` ao controle filho.
 */
export function FormField({
  id,
  label,
  hint,
  error,
  required = false,
  announceError = true,
  children,
  className = '',
}: FormFieldProps) {
  const trimmedHint = hint?.trim();
  const trimmedError = error?.trim();

  return (
    <div className={className}>
      <label htmlFor={id} className="block text-sm font-medium text-ink">
        {label}
        {required && (
          <span aria-hidden="true" className="ml-0.5 text-danger">
            *
          </span>
        )}
      </label>
      {children}
      {trimmedHint && (
        <p id={`${id}-hint`} className="mt-1 text-xs text-ink-subtle">
          {trimmedHint}
        </p>
      )}
      {trimmedError && (
        <p
          id={`${id}-error`}
          role={announceError ? 'alert' : undefined}
          className="mt-1 text-xs font-medium text-danger-text"
        >
          {trimmedError}
        </p>
      )}
    </div>
  );
}
