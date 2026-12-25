export interface SkipLinkProps {
  targetId?: string;
  label?: string;
}

/**
 * Atalho de teclado acessível para pular a navegação e ir direto ao conteúdo
 * principal (UX-07, WCAG 2.4.1). Oculto visualmente até receber foco.
 */
export function SkipLink({
  targetId = 'main-content',
  label = 'Pular para o conteúdo principal',
}: SkipLinkProps) {
  return (
    <a
      href={`#${targetId}`}
      onClick={(event) => {
        const target = document.getElementById(targetId);
        if (target) {
          event.preventDefault();
          target.focus();
        }
      }}
      className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-50 focus:rounded-lg focus:bg-brand focus:px-4 focus:py-2.5 focus:text-sm focus:font-semibold focus:text-white focus:shadow-lg focus:ring-2 focus:ring-white focus:ring-offset-2 focus:ring-offset-brand focus:outline-2 focus:outline-transparent"
    >
      {label}
    </a>
  );
}
