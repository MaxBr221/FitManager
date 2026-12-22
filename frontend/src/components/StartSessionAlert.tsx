interface StartSessionAlertProps {
  message: string;
  hasActiveConflict: boolean;
  isResolvingActive?: boolean;
  onContinueActive: () => void;
  onDismiss: () => void;
}

/** Alerta padronizado para erros/conflito 409 ao iniciar uma sessão de treino (ALP-05). */
export function StartSessionAlert({
  message,
  hasActiveConflict,
  isResolvingActive = false,
  onContinueActive,
  onDismiss,
}: StartSessionAlertProps) {
  return (
    <div
      role="alert"
      className="flex flex-col items-start gap-3 rounded-2xl border border-amber-300 bg-amber-50 p-4 text-sm text-amber-950 sm:flex-row sm:items-center sm:justify-between"
    >
      <span>{message}</span>
      <div className="flex flex-wrap items-center gap-2">
        {hasActiveConflict && (
          <button
            type="button"
            disabled={isResolvingActive}
            onClick={onContinueActive}
            className="shrink-0 rounded-lg bg-amber-900 px-3 py-1.5 text-xs font-semibold text-white transition hover:bg-amber-800 focus:ring-2 focus:ring-amber-900/30 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60"
          >
            {isResolvingActive
              ? 'Abrindo...'
              : 'Continuar treino em andamento'}
          </button>
        )}
        <button
          type="button"
          onClick={onDismiss}
          className="shrink-0 rounded-lg border border-amber-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-amber-900 transition hover:bg-amber-100 focus:ring-2 focus:ring-amber-500/30 focus:outline-none"
        >
          Fechar
        </button>
      </div>
    </div>
  );
}
