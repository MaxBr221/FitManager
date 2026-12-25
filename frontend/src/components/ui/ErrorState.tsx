import type { StateVariant } from './LoadingState.tsx';

export interface ErrorStateProps {
  title?: string;
  message: string;
  onRetry?: () => void;
  retryLabel?: string;
  retryAriaLabel?: string;
  variant?: StateVariant;
  className?: string;
}

/**
 * Estado padronizado de erro com ação opcional de nova tentativa (UX-05).
 */
export function ErrorState({
  title,
  message,
  onRetry,
  retryLabel = 'Tentar novamente',
  retryAriaLabel,
  variant = 'card',
  className = '',
}: ErrorStateProps) {
  const containerClasses =
    variant === 'compact'
      ? 'flex flex-col items-start gap-2 rounded-lg border border-danger-border bg-danger-bg px-3 py-2.5 text-sm text-danger-text sm:flex-row sm:items-center sm:justify-between'
      : 'flex flex-col items-start gap-3 rounded-2xl border border-danger-border bg-danger-bg p-5 text-sm text-danger-text sm:flex-row sm:items-center sm:justify-between';

  return (
    <div role="alert" className={`${containerClasses} ${className}`.trim()}>
      <div className="min-w-0">
        {title && <p className="font-semibold text-danger-text">{title}</p>}
        <p className={title ? 'mt-0.5 break-words' : 'break-words'}>
          {message}
        </p>
      </div>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          aria-label={retryAriaLabel}
          className="inline-flex min-h-11 shrink-0 items-center justify-center rounded-lg border border-danger bg-surface px-3.5 py-2 text-xs font-semibold text-danger-text transition hover:border-danger-hover hover:bg-danger/10 focus-visible:ring-2 focus-visible:ring-danger focus-visible:ring-offset-1 focus-visible:outline-2 focus-visible:outline-transparent sm:min-h-9 sm:px-3 sm:py-1.5"
        >
          {retryLabel}
        </button>
      )}
    </div>
  );
}
