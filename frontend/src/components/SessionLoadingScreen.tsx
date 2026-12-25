import { BrandLogo } from './BrandLogo.tsx';
import { LoadingState } from './ui/LoadingState.tsx';

export function SessionLoadingScreen() {
  return (
    <main
      className="flex min-h-screen items-center justify-center bg-canvas px-4 py-12 text-ink"
      aria-busy="true"
    >
      <section className="flex w-full max-w-md flex-col items-center gap-4 rounded-2xl border border-border-default bg-surface p-8 text-center shadow-sm">
        <BrandLogo size="md" showWordmark />
        <LoadingState variant="compact" message="Verificando sessão..." />
      </section>
    </main>
  );
}
