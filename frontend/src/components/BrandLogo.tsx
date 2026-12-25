type BrandLogoSize = 'sm' | 'md' | 'lg';

interface BrandLogoProps {
  size?: BrandLogoSize;
  showWordmark?: boolean;
  inverse?: boolean;
  className?: string;
}

const MARK_SIZE_CLASSES: Record<BrandLogoSize, string> = {
  sm: 'h-7 w-7',
  md: 'h-9 w-9',
  lg: 'h-11 w-11',
};

const WORDMARK_SIZE_CLASSES: Record<BrandLogoSize, string> = {
  sm: 'text-base',
  md: 'text-lg',
  lg: 'text-xl',
};

/**
 * Marca visual compacta do FitManager (UX-01).
 * O ícone SVG é decorativo (`aria-hidden`); o nome acessível fica no wordmark ou no heading da tela.
 */
export function BrandLogo({
  size = 'md',
  showWordmark = false,
  inverse = false,
  className = '',
}: BrandLogoProps) {
  return (
    <span className={`inline-flex items-center gap-2.5 ${className}`.trim()}>
      <svg
        aria-hidden="true"
        viewBox="0 0 32 32"
        fill="none"
        className={`shrink-0 ${MARK_SIZE_CLASSES[size]}`}
      >
        <rect width="32" height="32" rx="8" fill="#047857" />
        <rect x="6.5" y="11" width="3" height="10" rx="1.5" fill="#FFFFFF" />
        <rect x="22.5" y="11" width="3" height="10" rx="1.5" fill="#FFFFFF" />
        <rect x="10.5" y="14.25" width="11" height="3.5" rx="1.5" fill="#FFFFFF" />
        <rect x="4.5" y="13.25" width="1.5" height="5.5" rx="0.75" fill="#A7F3D0" />
        <rect x="26" y="13.25" width="1.5" height="5.5" rx="0.75" fill="#A7F3D0" />
      </svg>
      {showWordmark && (
        <span
          className={`font-bold tracking-tight ${inverse ? 'text-white' : 'text-ink'} ${WORDMARK_SIZE_CLASSES[size]}`}
        >
          FitManager
        </span>
      )}
    </span>
  );
}
