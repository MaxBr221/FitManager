import { Link, useLocation } from 'react-router-dom';
import { ROUTES } from '../auth/authorization.ts';

interface NavItem {
  to: string;
  label: string;
  isActive: (pathname: string) => boolean;
  icon: (active: boolean) => React.ReactNode;
}

const NAV_ITEMS: readonly NavItem[] = [
  {
    to: ROUTES.student,
    label: 'Início',
    isActive: (pathname) => pathname === ROUTES.student,
    icon: (active) => (
      <svg
        aria-hidden="true"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth={active ? 2.2 : 1.8}
        strokeLinecap="round"
        strokeLinejoin="round"
        className="h-5 w-5"
      >
        <path d="M3 10.5 12 3l9 7.5" />
        <path d="M5 9.5V20a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V9.5" />
        <path d="M9.5 21v-6h5v6" />
      </svg>
    ),
  },
  {
    to: ROUTES.studentWorkoutPlan,
    label: 'Ficha',
    isActive: (pathname) =>
      pathname === ROUTES.studentWorkoutPlan ||
      pathname.startsWith(`${ROUTES.studentWorkoutPlan}/`),
    icon: (active) => (
      <svg
        aria-hidden="true"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth={active ? 2.2 : 1.8}
        strokeLinecap="round"
        strokeLinejoin="round"
        className="h-5 w-5"
      >
        <rect x="4" y="4" width="16" height="16" rx="2" />
        <path d="M8 9h8" />
        <path d="M8 13h8" />
        <path d="M8 17h5" />
      </svg>
    ),
  },
  {
    to: ROUTES.studentHistory,
    label: 'Histórico',
    isActive: (pathname) =>
      pathname === ROUTES.studentHistory ||
      pathname.startsWith(`${ROUTES.studentHistory}/`),
    icon: (active) => (
      <svg
        aria-hidden="true"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth={active ? 2.2 : 1.8}
        strokeLinecap="round"
        strokeLinejoin="round"
        className="h-5 w-5"
      >
        <circle cx="12" cy="12" r="9" />
        <path d="M12 7v5l3 2" />
      </svg>
    ),
  },
  {
    to: ROUTES.studentFrequency,
    label: 'Frequência',
    isActive: (pathname) =>
      pathname === ROUTES.studentFrequency ||
      pathname.startsWith(`${ROUTES.studentFrequency}/`),
    icon: (active) => (
      <svg
        aria-hidden="true"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth={active ? 2.2 : 1.8}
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
    ),
  },
];

/**
 * Barra de navegação inferior fixa exclusiva para telas móveis (< 640px)
 * na Área do Aluno (ALP-10), respeitando safe-area e alvos de toque ≥ 44px.
 */
export function StudentBottomNav() {
  const { pathname } = useLocation();

  return (
    <nav
      aria-label="Navegação da Área do Aluno"
      className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-200 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur sm:hidden"
    >
      <ul className="grid grid-cols-4">
        {NAV_ITEMS.map((item) => {
          const active = item.isActive(pathname);
          return (
            <li key={item.to}>
              <Link
                to={item.to}
                aria-current={active ? 'page' : undefined}
                className={`flex min-h-14 flex-col items-center justify-center gap-0.5 px-1 text-[11px] font-medium transition focus-visible:ring-2 focus-visible:ring-slate-900/20 focus-visible:outline-none focus-visible:ring-inset ${
                  active
                    ? 'font-semibold text-slate-900'
                    : 'text-slate-500 hover:text-slate-900'
                }`}
              >
                {item.icon(active)}
                <span className="truncate">{item.label}</span>
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
