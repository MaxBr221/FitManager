import { Link, useLocation } from 'react-router-dom';
import { STUDENT_NAV_ITEMS } from '../student/navigation.ts';

/**
 * Barra de navegação horizontal persistente para telas >= 640px na Área do Aluno (UX-03).
 * No mobile (< 640px) fica oculta dando lugar à `StudentBottomNav`.
 */
export function StudentDesktopNav() {
  const { pathname } = useLocation();

  return (
    <nav
      aria-label="Menu da Área do Aluno"
      className="hidden border-b border-border-default bg-surface sm:block"
    >
      <div className="mx-auto max-w-5xl px-4 sm:px-6">
        <ul className="-mx-1 flex items-center gap-1 overflow-x-auto px-1 py-2 scroll-px-2">
          {STUDENT_NAV_ITEMS.map((item) => {
            const active = item.isActive(pathname);
            return (
              <li key={item.key} className="shrink-0">
                <Link
                  to={item.to}
                  aria-current={active ? 'page' : undefined}
                  className={`inline-flex min-h-11 items-center rounded-lg px-3 py-1.5 text-sm whitespace-nowrap transition focus-visible:ring-2 focus-visible:ring-brand focus-visible:ring-offset-1 focus-visible:outline-none md:min-h-9 ${
                    active
                      ? 'border border-brand-soft-border bg-brand-soft font-semibold text-brand-hover'
                      : 'border border-transparent font-medium text-ink-muted hover:bg-surface-subtle hover:text-ink'
                  }`}
                >
                  {item.label}
                </Link>
              </li>
            );
          })}
        </ul>
      </div>
    </nav>
  );
}
