import { ChevronLeft, ChevronRight } from "lucide-react";
import { Btn } from "./Btn";

export function Paginacion({ pagina, totalPaginas, onChange }: {
  pagina: number; totalPaginas: number; onChange: (pagina: number) => void;
}) {
  if (totalPaginas < 2) return null;
  return <nav aria-label="Paginación" className="flex flex-wrap items-center justify-center gap-3">
    <Btn type="button" variant="secondary" size="sm" disabled={pagina === 0} onClick={() => onChange(pagina - 1)}>
      <ChevronLeft size={15} />Anterior
    </Btn>
    <span className="text-sm text-slate-600" aria-live="polite">Página {pagina + 1} de {totalPaginas}</span>
    <Btn type="button" variant="secondary" size="sm" disabled={pagina + 1 >= totalPaginas} onClick={() => onChange(pagina + 1)}>
      Siguiente<ChevronRight size={15} />
    </Btn>
  </nav>;
}
