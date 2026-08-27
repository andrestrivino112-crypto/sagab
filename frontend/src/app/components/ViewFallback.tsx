export function ViewFallback() {
  return (
    <div className="flex h-full min-h-40 w-full items-center justify-center p-12" role="status" aria-live="polite">
      <span className="sr-only">Cargando…</span>
      <div className="h-8 w-8 animate-spin rounded-full border-2 border-[#2E75B6] border-t-transparent" aria-hidden="true" />
    </div>
  );
}
