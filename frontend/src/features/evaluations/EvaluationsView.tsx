import { useCallback, useEffect, useState } from "react";
import { ClipboardCheck, Clock3, Copy, FileText, Plus, Printer, RefreshCw } from "lucide-react";
import type { RolSistema } from "../../api/auth";
import { asignaciones, type AsignacionOpcion } from "../../api/sagab";
import { Btn } from "../../app/components/Btn";
import { evaluations, evaluationError, formatDate, inputClass, newQuestion, type Evaluation, type EvaluationDraft } from "./api";
import { Paginacion } from "../../app/components/Paginacion";
import { usePagina } from "../../app/hooks/usePagina";
import { EvaluationPaper } from "./EvaluationPaper";
import { EvaluationEditor } from "./EvaluationEditor";
import { EvaluationJobsPanel } from "./EvaluationJobsPanel";
import { EvaluationResults } from "./EvaluationResults";

export function EvaluationsView({ rol }: { rol: RolSistema }) {
  const [opciones, setOpciones] = useState<AsignacionOpcion[]>([]);
  const [idAsignacion, setIdAsignacion] = useState(0);
  const [pagina, setPagina] = useState(0);
  const [q, setQ] = useState("");
  const [estado, setEstado] = useState("");
  const [papel, setPapel] = useState<number | "blanco" | null>(null);
  const [editor, setEditor] = useState<Evaluation | null>(null);
  const [resultados, setResultados] = useState<Evaluation | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [cargandoAsignaciones, setCargandoAsignaciones] = useState(true);
  const [ocupado, setOcupado] = useState(false);
  const autorizado = rol === "DOCENTE" || rol === "SUPER_ADMIN";
  useEffect(() => {
    if (!autorizado) return;
    let vigente = true;
    void asignaciones.mias().then(datos => {
      if (!vigente) return;
      setOpciones(datos); setIdAsignacion(datos.find(a => a.periodoActivo)?.idAsignacion ?? datos[0]?.idAsignacion ?? 0);
      setCargandoAsignaciones(false);
    }).catch(e => { if (vigente) { setError(evaluationError(e)); setCargandoAsignaciones(false); } });
    return () => { vigente = false; };
  }, [autorizado]);
  const buscar = useCallback((p: number) => idAsignacion ? evaluations.pagina(idAsignacion, q, estado, p)
    : Promise.resolve({ contenido: [], totalElementos: 0, totalPaginas: 0, pagina: 0, tamano: 8 }), [idAsignacion, q, estado]);
  const { datos, error: errorLista, cargando: cargandoLista, actualizar: cargar } = usePagina(buscar, pagina, setPagina);
  const cargando = cargandoAsignaciones || cargandoLista;
  const crear = async (plantilla: boolean) => {
    setOcupado(true); setError(null);
    const apertura = new Date(); apertura.setHours(apertura.getHours() + 1);
    const cierre = new Date(apertura); cierre.setDate(cierre.getDate() + 7);
    const draft: EvaluationDraft = { idAsignacion, titulo: plantilla ? "Evaluación de repaso" : "Nueva evaluación", descripcion: "", instrucciones: "Lea las preguntas y revise sus respuestas antes de entregar.", parcial: 1,
      apertura: apertura.toISOString(), cierre: cierre.toISOString(), duracionMinutos: 30, intentosMaximos: 1,
      mezclarPreguntas: false, mezclarOpciones: false, mostrarCorrectas: false, publicacionResultados: "INMEDIATO",
      preguntas: plantilla ? [newQuestion("OPCION_UNICA"), newQuestion("VERDADERO_FALSO"), newQuestion("RESPUESTA_LARGA")] : [], revision: 0 };
    try { const nueva = await evaluations.crear(draft); setEditor(nueva); cargar(); }
    catch (e) { setError(evaluationError(e)); } finally { setOcupado(false); }
  };
  const duplicar = async (item: Evaluation) => {
    setOcupado(true); setError(null);
    try { setEditor(await evaluations.duplicar(item.idEvaluacion)); cargar(); }
    catch (e) { setError(evaluationError(e)); } finally { setOcupado(false); }
  };
  if (!autorizado) return <p role="alert" className="p-6">Su rol no puede gestionar evaluaciones.</p>;
  if (editor) return <EvaluationEditor key={editor.idEvaluacion} initial={editor} onClose={() => { setEditor(null); void cargar(); }} />;
  if (resultados) return <EvaluationResults evaluacion={resultados} onClose={() => setResultados(null)} />;
  return <section className="mx-auto max-w-6xl space-y-5 p-4 sm:p-7">
    <header className="flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-[#143A5A] p-5 text-white sm:p-6">
      <h1 className="flex items-center gap-3 text-2xl font-bold"><ClipboardCheck aria-hidden="true" />Evaluaciones</h1>
      <div className="flex flex-wrap gap-2">
        <Btn type="button" variant="secondary" disabled={!idAsignacion || ocupado} onClick={() => void crear(false)}><Plus size={16} />Nueva evaluación</Btn>
        <Btn type="button" variant="secondary" disabled={!idAsignacion || ocupado} onClick={() => void crear(true)}>Usar plantilla digital</Btn>
        <Btn type="button" variant="secondary" onClick={() => setPapel("blanco")}><Printer size={16} />Plantilla en papel</Btn>
      </div>
    </header>
    {rol === "SUPER_ADMIN" && <EvaluationJobsPanel />}
    <div className="grid items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 sm:grid-cols-2 lg:grid-cols-[2fr_2fr_1fr_auto]">
      <label className="text-sm font-medium">Materia y curso<select className={inputClass} value={idAsignacion} onChange={e => {
        setIdAsignacion(Number(e.target.value)); setPagina(0); setError(null);
      }}>{!opciones.length && <option value="0">Sin asignaciones disponibles</option>}{opciones.map(a =>
        <option key={a.idAsignacion} value={a.idAsignacion}>{a.materia} · {a.paralelo} · {a.docente}</option>)}</select></label>
      <label className="text-sm font-medium">Buscar evaluación<input type="search" placeholder="Título de la evaluación" className={inputClass} maxLength={150}
        value={q} onChange={e => { setQ(e.target.value); setPagina(0); }} /></label>
      <label className="text-sm font-medium">Estado<select className={inputClass} value={estado} onChange={e => { setEstado(e.target.value); setPagina(0); }}>
        <option value="">Todos</option><option value="BORRADOR">Borrador</option><option value="PUBLICADA">Publicada</option></select></label>
      <Btn type="button" variant="secondary" disabled={cargando || !idAsignacion} onClick={cargar}><RefreshCw size={15} />Actualizar</Btn>
    </div>
    {(error || errorLista) && <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-800">{error || errorLista}</p>}
    {cargando ? <p role="status" className="p-6 text-slate-600">Cargando evaluaciones…</p> : datos && <>
      <p className="text-sm text-slate-600" aria-live="polite">{datos.totalElementos} {datos.totalElementos === 1 ? "evaluación" : "evaluaciones"}</p>
      {!datos.contenido.length ? <div className="rounded-xl border border-dashed border-slate-300 bg-white p-8 text-center">
        <ClipboardCheck className="mx-auto text-sky-700" size={30} /><h2 className="mt-3 font-semibold">
          {q || estado ? "Ninguna evaluación coincide con la búsqueda" : "Todavía no hay evaluaciones en esta asignación"}</h2>
      </div> : <div className="grid gap-4 md:grid-cols-2">{datos.contenido.map(item =>
        <article key={item.idEvaluacion} className="flex flex-col gap-3 rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between"><span className="text-xs font-semibold text-slate-600">Parcial {item.parcial}</span>
            <span className={`rounded-full px-3 py-1 text-xs font-semibold ${item.estado === "BORRADOR" ? "bg-amber-50 text-amber-800" : "bg-teal-50 text-teal-800"}`}>
              {item.estado === "BORRADOR" ? "Borrador" : "Publicada"}</span></div>
          <h2 className="break-words text-lg font-bold text-[#143A5A]">{item.titulo}</h2>
          <div className="flex flex-wrap items-center gap-2 text-sm text-slate-600"><FileText size={15} />{item.preguntas.length} preguntas · {item.puntosTotales} puntos <Clock3 size={15} />{item.duracionMinutos} min</div>
          <p className="text-xs text-slate-600">Abre {formatDate(item.apertura)} · Cierra {formatDate(item.cierre)}</p>
          <div className="mt-auto flex flex-wrap gap-2 border-t border-slate-100 pt-3">
            <Btn type="button" onClick={() => setEditor(item)}>{item.estado === "BORRADOR" ? "Editar borrador" : "Ver evaluación"}</Btn>
            {item.estado === "PUBLICADA" && <Btn type="button" variant="secondary" onClick={() => setResultados(item)}>Resultados y revisión</Btn>}
            <Btn type="button" variant="secondary" onClick={() => setPapel(item.idEvaluacion)}><Printer size={14} />Hoja para imprimir</Btn>
            <Btn type="button" variant="ghost" disabled={ocupado} onClick={() => void duplicar(item)}><Copy size={14} />Duplicar</Btn>
          </div>
        </article>)}</div>}
      <Paginacion pagina={pagina} totalPaginas={datos.totalPaginas} onChange={setPagina} />
    </>}
    {papel !== null && <EvaluationPaper id={papel === "blanco" ? undefined : papel} onClose={() => setPapel(null)} />}
  </section>;
}
