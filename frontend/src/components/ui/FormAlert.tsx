import type { ReactNode } from 'react';

export type FormAlertVariant = 'error' | 'success' | 'info';

const VARIANT_CLASSES: Record<FormAlertVariant, string> = {
  error: 'border-danger-border bg-danger-bg text-danger-text',
  success: 'border-success-border bg-success-bg text-success-text',
  info: 'border-border-default bg-surface-subtle text-ink-muted',
};

export interface FormAlertProps {
  id?: string;
  variant?: FormAlertVariant;
  children: ReactNode;
  className?: string;
}

export function FormAlert({
  id,
  variant = 'error',
  children,
  className = '',
}: FormAlertProps) {
  const role = variant === 'error' ? 'alert' : 'status';
  return (
    <div
      id={id}
      role={role}
      className={`rounded-lg border px-3 py-2 text-sm ${VARIANT_CLASSES[variant]} ${className}`.trim()}
    >
      {children}
    </div>
  );
}
