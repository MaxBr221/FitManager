import { Outlet } from 'react-router-dom';
import { StudentBottomNav } from '../StudentBottomNav.tsx';
import { StudentDesktopNav } from '../StudentDesktopNav.tsx';
import { SkipLink } from '../ui/SkipLink.tsx';

/**
 * Shell mobile-first da Área do Aluno (UX-02 / UX-03 / UX-06 / UX-07).
 * Mantém persistentes o skip link, a navegação desktop (`sm:block`) e a barra
 * inferior móvel (`sm:hidden`) entre transições de rota `/aluno/**`.
 */
export function StudentLayout() {
  return (
    <div
      data-layout="student"
      className="min-h-screen overflow-x-clip bg-canvas text-ink"
    >
      <SkipLink />
      <StudentDesktopNav />
      <Outlet />
      <StudentBottomNav />
    </div>
  );
}
