export type StateVariant = 'card' | 'compact';

export interface LoadingStateProps {
  message?: string;
  variant?: StateVariant;
  className?: string;
}

/**
 * Estado padronizado de carregamento (UX-05).
 * Usa `role="status"` + spinner decorativo respeitando `prefers-reduced-motion`.
 */
export function LoadingState({
  message = 'Carregando...',
  variant = 'card',
  className = '',
}: LoadingStateProps) {
  const containerClasses =
    variant === 'compact'
      ? 'flex items-center justify-center gap-2.5 text-sm font-medium text-ink-muted'
      : 'flex flex-col items-center justify-center gap-3 rounded-2xl border border-border-default bg-surface p-8 text-center text-sm font-medium text-ink-muted shadow-sm';

  return (
    <div
      role="status"
      aria-live="polite"
      className={`${containerClasses} ${className}`.trim()}
    >
      <svg
        aria-hidden="true"
        viewBox="0 0 24 24"
        fill="none"
        className="h-5 w-5 shrink-0 animate-spin text-brand motion-reduce:animate-none"
      >
        <circle
          cx="12"
          cy="12"
          r="9"
          stroke="currentColor"
          strokeOpacity="0.25"
          strokeWidth="3"
        />
        <path
          d="M21 12a9 9 0 0 0-9-9"
          stroke="currentColor"
          strokeWidth="3"
          strokeLinecap="round"
        />
      </svg>
      <span>{message}</span>
    </div>
  );
}
