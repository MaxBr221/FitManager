import type { ReactNode } from 'react';
import { Link, useLocation } from 'react-router-dom';
import {
  STUDENT_MOBILE_NAV_ITEMS,
  type MobileStudentNavKey,
} from '../student/navigation.ts';

function renderIcon(key: MobileStudentNavKey, active: boolean): ReactNode {
  const strokeWidth = active ? 2.2 : 1.8;
  switch (key) {
    case 'home':
      return (
        <svg
          aria-hidden="true"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeLinejoin="round"
          className="h-5 w-5"
        >
          <path d="M3 10.5 12 3l9 7.5" />
          <path d="M5 9.5V20a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V9.5" />
          <path d="M9.5 21v-6h5v6" />
        </svg>
      );
    case 'plan':
      return (
        <svg
          aria-hidden="true"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeLinejoin="round"
          className="h-5 w-5"
        >
          <rect x="4" y="4" width="16" height="16" rx="2" />
          <path d="M8 9h8" />
          <path d="M8 13h8" />
          <path d="M8 17h5" />
        </svg>
      );
    case 'history':
      return (
        <svg
          aria-hidden="true"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeLinejoin="round"
          className="h-5 w-5"
        >
          <circle cx="12" cy="12" r="9" />
          <path d="M12 7v5l3 2" />
        </svg>
      );
    case 'frequency':
      return (
        <svg
          aria-hidden="true"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeLinejoin="round"
          className="h-5 w-5"
        >
          <rect x="3" y="5" width="18" height="16" rx="2" />
          <path d="M16 3v4" />
          <path d="M8 3v4" />
          <path d="M3 10h18" />
          <path d="M8 15h.01" />
          <path d="M12 15h.01" />
          <path d="M16 15h.01" />
        </svg>
      );
    default: {
      const exhaustive: never = key;
      return exhaustive;
    }
  }
}

/**
 * Barra de navegação inferior fixa exclusiva para telas móveis (< 640px)
 * na Área do Aluno (ALP-10 / UX-03), respeitando safe-area e alvos de toque ≥ 44px.
 */
export function StudentBottomNav() {
  const { pathname } = useLocation();

  return (
    <nav
      aria-label="Navegação da Área do Aluno"
      className="fixed inset-x-0 bottom-0 z-30 border-t border-border-default bg-surface/95 pb-[env(safe-area-inset-bottom)] backdrop-blur sm:hidden"
    >
      <ul className="grid auto-cols-fr grid-flow-col">
        {STUDENT_MOBILE_NAV_ITEMS.map((item) => {
          const active = item.isActive(pathname);
          return (
            <li key={item.key} className="min-w-0">
              <Link
                to={item.to}
                aria-current={active ? 'page' : undefined}
                className={`flex min-h-14 flex-col items-center justify-center gap-0.5 px-1 text-[11px] transition focus-visible:ring-2 focus-visible:ring-brand focus-visible:outline-none focus-visible:ring-inset ${
                  active
                    ? 'font-semibold text-brand'
                    : 'font-medium text-ink-subtle hover:text-ink'
                }`}
              >
                {renderIcon(item.key, active)}
                <span className="max-w-full truncate">{item.label}</span>
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
