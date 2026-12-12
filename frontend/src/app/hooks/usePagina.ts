import { useEffect, useState } from "react";
import type { Pagina } from "../../api/sagab";

/** La respuesta pertenece únicamente al filtro y a la página que la solicitaron. */
export function usePagina<P extends Pagina<unknown>>(buscar: (pagina: number) => Promise<P>, pagina: number,
                             setPagina: (p: number) => void) {
  const [datos, setDatos] = useState<P | null>(null);
  const [error, setError] = useState("");
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    let vigente = true;
    setDatos(null); setError("");
    const timer = window.setTimeout(() => {
      void buscar(pagina).then(respuesta => {
        if (!vigente) return;
        const ultima = Math.max(0, respuesta.totalPaginas - 1);
        if (pagina > ultima) setPagina(ultima);
        else setDatos(respuesta);
      }).catch(e => { if (vigente) setError(e instanceof Error ? e.message : "No se pudo cargar la página."); });
    }, 200);
    return () => { vigente = false; window.clearTimeout(timer); };
  }, [buscar, pagina, setPagina, revision]);
  return { datos, error, cargando: !datos && !error, actualizar: () => setRevision(r => r + 1) };
}
