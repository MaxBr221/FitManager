import { Outlet } from 'react-router-dom';
import { StudentBottomNav } from '../StudentBottomNav.tsx';
import { StudentDesktopNav } from '../StudentDesktopNav.tsx';

/**
 * Shell mobile-first da Área do Aluno (UX-02 / UX-03 / UX-06).
 * Mantém persistentes a navegação desktop (`sm:block`) e a barra inferior
 * móvel (`sm:hidden`) entre transições de rota `/aluno/**`.
 */
export function StudentLayout() {
  return (
    <div
      data-layout="student"
      className="min-h-screen overflow-x-clip bg-canvas text-ink"
    >
      <StudentDesktopNav />
      <Outlet />
      <StudentBottomNav />
    </div>
  );
}
