import type { ReactNode } from 'react';
import type { StateVariant } from './LoadingState.tsx';

export interface EmptyStateProps {
  title?: string;
  description?: string;
  icon?: ReactNode;
  action?: ReactNode;
  variant?: StateVariant;
  headingLevel?: 'h2' | 'h3';
  className?: string;
}

/**
 * Estado vazio reutilizável com orientação clara e ação opcional (UX-05).
 */
export function EmptyState({
  title,
  description,
  icon,
  action,
  variant = 'card',
  headingLevel = 'h2',
  className = '',
}: EmptyStateProps) {
  const Heading = headingLevel;

  if (variant === 'compact') {
    return (
      <div
        className={`rounded-xl border border-dashed border-border-strong bg-canvas p-5 text-sm text-ink-muted ${className}`.trim()}
      >
        {icon && (
          <div
            aria-hidden="true"
            className="mb-2 flex h-9 w-9 items-center justify-center rounded-full bg-surface-subtle text-ink-muted"
          >
            {icon}
          </div>
        )}
        {title && (
          <Heading className="text-sm font-semibold text-ink">{title}</Heading>
        )}
        {description && (
          <p className={title ? 'mt-1 text-sm text-ink-muted' : 'text-sm text-ink-muted'}>
            {description}
          </p>
        )}
        {action && <div className="mt-3">{action}</div>}
      </div>
    );
  }

  return (
    <section
      className={`rounded-2xl border border-dashed border-border-strong bg-surface p-8 text-center shadow-sm ${className}`.trim()}
    >
      {icon && (
        <div
          aria-hidden="true"
          className="mx-auto mb-3 flex h-11 w-11 items-center justify-center rounded-full bg-surface-subtle text-ink-muted"
        >
          {icon}
        </div>
      )}
      {title && <Heading className="text-lg font-semibold text-ink">{title}</Heading>}
      {description && (
        <p
          className={`mx-auto max-w-md text-sm text-ink-muted ${title ? 'mt-2' : ''}`.trim()}
        >
          {description}
        </p>
      )}
      {action && <div className="mt-5 flex justify-center">{action}</div>}
    </section>
  );
}
