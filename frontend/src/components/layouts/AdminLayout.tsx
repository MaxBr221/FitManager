import { Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext.tsx';
import { ROUTES } from '../../auth/authorization.ts';
import { BrandLogo } from '../BrandLogo.tsx';
import { Badge } from '../ui/Badge.tsx';
import { SkipLink } from '../ui/SkipLink.tsx';

const GLOBAL_SECTIONS = [
  { label: 'Visão geral', current: true },
  { label: 'Academias', current: false },
  { label: 'Biblioteca padrão', current: false },
  { label: 'Contas e auditoria', current: false },
] as const;

/**
 * Layout exclusivo do Administrador da Plataforma (UX-02, ADR-0001).
 * Estritamente global: não exibe seletor de academia nem dados privados de academias.
 */
export function AdminLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  function handleLogout() {
    logout();
    navigate(ROUTES.login, { replace: true });
  }

  return (
    <div
      data-layout="admin"
      className="flex min-h-screen flex-col overflow-x-clip bg-canvas text-ink"
    >
      <SkipLink />
      <header className="border-b border-white/10 bg-ink text-white">
        <div className="mx-auto flex max-w-7xl items-center justify-between gap-4 px-4 py-3 sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <BrandLogo size="sm" showWordmark inverse />
            <span className="hidden rounded-full border border-white/25 bg-white/10 px-2.5 py-0.5 text-xs font-semibold text-white sm:inline-flex">
              Governança global
            </span>
          </div>

          <div className="flex min-w-0 items-center gap-3">
            {user && (
              <span className="hidden max-w-48 truncate text-sm text-white/80 md:inline lg:max-w-64">
                {user.name}
              </span>
            )}
            <button
              type="button"
              onClick={handleLogout}
              className="inline-flex min-h-11 shrink-0 items-center justify-center rounded-lg border border-white/50 bg-transparent px-3 py-1.5 text-sm font-semibold text-white transition hover:bg-white/10 focus-visible:ring-2 focus-visible:ring-white focus-visible:ring-offset-2 focus-visible:ring-offset-ink focus-visible:outline-none sm:min-h-9"
            >
              Sair
            </button>
          </div>
        </div>
      </header>

      <div className="mx-auto flex w-full max-w-7xl flex-1 flex-col md:flex-row">
        <aside
          aria-label="Seções de administração global"
          className="border-b border-border-default bg-surface px-4 py-3 md:w-64 md:shrink-0 md:border-r md:border-b-0 md:p-5"
        >
          <div className="mb-3 hidden md:block">
            <Badge variant="neutral">Plataforma</Badge>
          </div>
          <ul className="flex gap-2 overflow-x-auto md:flex-col md:gap-1">
            {GLOBAL_SECTIONS.map((item) => (
              <li key={item.label} className="shrink-0">
                <span
                  className={`flex min-h-10 items-center rounded-lg px-3 py-2 text-sm font-medium ${
                    item.current
                      ? 'bg-ink text-white'
                      : 'text-ink-subtle'
                  }`}
                >
                  {item.label}
                  {!item.current && <span className="sr-only"> (em breve)</span>}
                </span>
              </li>
            ))}
          </ul>
        </aside>

        <main
          id="main-content"
          tabIndex={-1}
          className="min-w-0 flex-1 px-4 py-6 sm:px-6 md:p-8"
        >
          <Outlet />
        </main>
      </div>
    </div>
  );
}
