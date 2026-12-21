export function SessionLoadingScreen() {
  return (
    <main
      className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12 text-slate-900"
      aria-busy="true"
    >
      <section className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
        <p className="text-sm font-medium text-slate-600" role="status">
          Verificando sessão...
        </p>
      </section>
    </main>
  );
}
