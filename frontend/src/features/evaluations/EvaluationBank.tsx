import { useCallback, useState } from "react";
import { Btn } from "../../app/components/Btn";
import { Paginacion } from "../../app/components/Paginacion";
import { usePagina } from "../../app/hooks/usePagina";
import { evaluations, inputClass, type Evaluation, type Question } from "./api";

export function EvaluationBank({ actual, onImportar }: { actual: Evaluation; onImportar: (preguntas: Question[]) => void }) {
  const [abierto, setAbierto] = useState(false);
  return abierto ? <Selector actual={actual} onImportar={onImportar} />
    : <Btn type="button" variant="secondary" onClick={() => setAbierto(true)}>Abrir banco de preguntas</Btn>;
}

function Selector({ actual, onImportar }: { actual: Evaluation; onImportar: (preguntas: Question[]) => void }) {
  const [pagina, setPagina] = useState(0);
  const [id, setId] = useState(0);
  const buscar = useCallback((p: number) => evaluations.pagina(actual.idAsignacion, "", "", p), [actual.idAsignacion]);
  const { datos, error, cargando } = usePagina(buscar, pagina, setPagina);
  const disponibles = datos?.contenido.filter(e => e.idEvaluacion !== actual.idEvaluacion) ?? [];
  const seleccionada = disponibles.find(e => e.idEvaluacion === id);
  return <div className="space-y-3">
    {error && <p role="alert">{error}</p>}
    <label className="block text-sm font-medium">Banco de evaluaciones anteriores
      <select className={inputClass} value={seleccionada?.idEvaluacion ?? 0} disabled={cargando} onChange={e => setId(Number(e.target.value))}>
        <option value="0">{cargando ? "Cargando evaluaciones…" : "Seleccione una evaluación"}</option>
        {disponibles.map(e => <option key={e.idEvaluacion} value={e.idEvaluacion}>{e.titulo}</option>)}
      </select>
    </label>
    {datos && <Paginacion pagina={pagina} totalPaginas={datos.totalPaginas} onChange={setPagina} />}
    <Btn type="button" variant="secondary" disabled={!seleccionada} onClick={() => {
      if (seleccionada) onImportar(seleccionada.preguntas.map(p => ({ ...p, id: crypto.randomUUID(), idImagen: null })));
    }}>Importar preguntas</Btn>
  </div>;
}
