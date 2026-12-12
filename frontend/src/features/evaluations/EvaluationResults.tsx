import { useCallback, useState } from "react";
import { ArrowLeft, Download } from "lucide-react";
import { z } from "zod";
import { Campo, CONTROL, MensajeError } from "../../forms/Campo";
import { aNumero, numero, opcional } from "../../forms/reglas";
import { aplicarErroresApi, useFormulario } from "../../forms/useFormulario";
import { Btn } from "../../app/components/Btn";
import { Modal } from "../../app/components/Modal";
import { evaluations, evaluationError, inputClass, type Attempt, type Evaluation } from "./api";
import { usePagina } from "../../app/hooks/usePagina";
import { Paginacion } from "../../app/components/Paginacion";
import { QuestionAnswer } from "./QuestionAnswer";

export function EvaluationResults({ evaluacion, onClose }: { evaluacion: Evaluation; onClose: () => void }) {
  const [pagina, setPagina] = useState(0);
  const [q, setQ] = useState("");
  const [estado, setEstado] = useState("");
  const buscar = useCallback((p: number) => evaluations.resultadosPagina(evaluacion.idEvaluacion, q, estado, p),
    [evaluacion.idEvaluacion, q, estado]);
  const { datos, error: errorConsulta, cargando, actualizar: cargar } = usePagina(buscar, pagina, setPagina);
  const [error, setError] = useState<string | null>(null);
  const [revision, setRevision] = useState<Attempt | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const [confirmarPublicacion, setConfirmarPublicacion] = useState(false);
  const abrir = async (id: number) => {
    setError(null);
    try { const intento = await evaluations.revision(id); setRevision(intento); }
    catch (e) { setError(evaluationError(e)); }
  };
  const exportar = async (formato: "csv" | "pdf") => {
    try { const blob = await evaluations.exportar(evaluacion.idEvaluacion, formato); const url = URL.createObjectURL(blob); const link = document.createElement("a"); link.href = url; link.download = `evaluacion-${evaluacion.idEvaluacion}.${formato}`; link.click(); setTimeout(() => URL.revokeObjectURL(url), 1000); }
    catch (e) { setError(evaluationError(e)); }
  };
  return <section className="mx-auto max-w-6xl space-y-5 p-4 sm:p-7">
    <Btn type="button" variant="ghost" onClick={onClose}><ArrowLeft size={16} />Volver a evaluaciones</Btn>
    <div className="flex flex-wrap items-center justify-between gap-4"><div><h1 className="text-2xl font-bold text-[#143A5A]">{evaluacion.titulo}</h1><p className="mt-1 text-sm text-slate-600">Resultados, evidencia y revisión docente</p></div><div className="flex flex-wrap gap-2"><Btn type="button" variant="secondary" onClick={() => void exportar("csv")}><Download size={15} />CSV</Btn><Btn type="button" variant="secondary" onClick={() => void exportar("pdf")}><Download size={15} />PDF</Btn><Btn type="button" onClick={() => setConfirmarPublicacion(true)}>Publicar resultados completos</Btn></div></div>
    <div className="flex flex-wrap gap-3">
      <label className="min-w-48 flex-1 text-sm font-medium">Buscar estudiante<input type="search" className={inputClass} value={q} maxLength={120}
        onChange={e => { setQ(e.target.value); setPagina(0); }} /></label>
      <label className="text-sm font-medium">Estado del intento<select className={inputClass} value={estado} onChange={e => { setEstado(e.target.value); setPagina(0); }}>
        <option value="">Todos</option><option value="PENDIENTE">Pendiente</option><option value="EN_CURSO">En curso</option>
        <option value="PENDIENTE_REVISION">Pendiente de revisión</option><option value="CORREGIDO">Corregido</option></select></label>
    </div>
    {(error || errorConsulta) && <p role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">{error || errorConsulta}</p>}
    {cargando && <p role="status">Cargando resultados…</p>}
    {datos && <>
      <div className="grid gap-3 sm:grid-cols-3">{[["Estudiantes", datos.totales.estudiantes], ["Promedio oficial", datos.totales.promedio?.toFixed(2) ?? "Pendiente"], ["Revisión pendiente", datos.totales.pendientes]].map(([label, value]) => <div className="rounded-2xl border border-slate-200 bg-white p-5" key={label}><p className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</p><p className="mt-2 text-2xl font-bold text-[#143A5A]">{value}</p></div>)}</div>
      <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white"><table className="w-full text-left text-sm"><caption className="sr-only">Resultados por estudiante</caption><thead className="bg-slate-50 text-slate-600"><tr>{["Estudiante", "Estado", "Intentos", "Tiempo", "Nota", "Revisión"].map(label => <th key={label} className="p-3">{label}</th>)}</tr></thead><tbody>{datos.contenido.map(e => <tr key={e.idEstudiante} className="border-t border-slate-100"><td className="p-3 font-medium">{e.estudiante}</td><td className="p-3">{e.estado.replace(/_/g, " ")}</td><td className="p-3">{e.intentos}</td><td className="p-3">{e.segundosUtilizados == null ? "—" : `${Math.ceil(e.segundosUtilizados / 60)} min`}</td><td className="p-3 font-bold">{e.nota?.toFixed(2) ?? "Pendiente"}</td><td className="p-3">{e.idsIntentos.length > 0 && <select aria-label={`Revisar intentos de ${e.estudiante}`} className={inputClass} value="" onChange={event => { if (event.target.value) void abrir(Number(event.target.value)); }}><option value="">{e.pendientes ? `Revisar (${e.pendientes} pendientes)` : "Ver intento…"}</option>{e.idsIntentos.map((id, index) => <option key={id} value={id}>Intento {index + 1}</option>)}</select>}</td></tr>)}</tbody></table></div>
      {!datos.totalElementos && <p className="p-3 text-sm text-slate-600">No hay resultados para esta consulta.</p>}
      <Paginacion pagina={pagina} totalPaginas={datos.totalPaginas} onChange={setPagina} />
      <div className="grid gap-5 lg:grid-cols-2"><div className="rounded-2xl border border-slate-200 bg-white p-5"><h2 className="font-semibold text-[#143A5A]">Distribución de notas oficiales</h2>{Object.entries(datos.totales.distribucion).map(([rango, cantidad]) => <div key={rango} className="mt-4"><div className="flex justify-between text-sm"><span>{rango}</span><span>{cantidad}</span></div><progress className="mt-1 h-3 w-full accent-sky-700" value={cantidad} max={Math.max(1, datos.totales.estudiantes)} /></div>)}</div><div className="rounded-2xl border border-slate-200 bg-white p-5"><h2 className="font-semibold text-[#143A5A]">Preguntas con mayor dificultad</h2>{[...datos.preguntas].sort((a, b) => b.falladas - a.falladas).map(p => <p key={p.idPregunta} className="mt-3 text-sm text-slate-600"><span className="font-semibold text-slate-800">{p.falladas}/{p.corregidas}</span> · {p.enunciado}</p>)}</div></div>
    </>}
    {revision && <Modal title={`Intento ${revision.numero} · ${revision.titulo}`} onClose={() => !ocupado && setRevision(null)} size="lg">
      <RevisionIntento intento={revision} ocupado={ocupado} onConfirmar={async (puntos, observacion) => {
        setOcupado(true);
        try { await evaluations.revisar(revision.idIntento, puntos, observacion); setRevision(null); cargar(); return null; }
        catch (e) { setError(evaluationError(e)); return e; }
        finally { setOcupado(false); }
      }} />
    </Modal>}
    {confirmarPublicacion && <Modal title="Publicar resultados" onClose={() => !ocupado && setConfirmarPublicacion(false)}><p className="mb-4 text-sm text-slate-600">Se habilitarán los resultados de quienes hayan finalizado todos sus intentos y tengan la revisión completa. Las notas pendientes de revisión seguirán pendientes.</p><Btn type="button" disabled={ocupado} onClick={() => { setOcupado(true); void evaluations.publicarResultados(evaluacion.idEvaluacion).then(() => { setConfirmarPublicacion(false); return cargar(); }).catch(e => setError(evaluationError(e))).finally(() => setOcupado(false)); }}>Confirmar publicación</Btn></Modal>}
  </section>;
}

function RevisionIntento({ intento, ocupado, onConfirmar }: {
  intento: Attempt; ocupado: boolean; onConfirmar: (puntos: Record<string, number>, observacion: string) => Promise<unknown>;
}) {
  // Un campo por pregunta pendiente, con nombre posicional: los ids no sirven como ruta del formulario.
  const pendientes = intento.preguntas.filter(p => intento.pendientes.includes(p.id));
  const esquema = z.object({
    observacion: opcional(500),
    ...Object.fromEntries(pendientes.map((p, i) => [`p${i}`, numero(0, p.puntos)])),
  });
  const form = useFormulario<Record<string, string>>(esquema as unknown as z.ZodType<unknown, Record<string, string>>,
    { observacion: "", ...Object.fromEntries(pendientes.map((_, i) => [`p${i}`, ""])) });
  const { register, formState: { errors, isValid } } = form;
  const enviar = form.handleSubmit(async v => {
    const fallo = await onConfirmar(Object.fromEntries(pendientes.map((p, i) => [p.id, aNumero(v[`p${i}`])])), v.observacion);
    if (fallo) form.setError("root", { message: aplicarErroresApi(form, fallo) });
  });
  return <form className="space-y-5" onSubmit={enviar} noValidate>
    {intento.preguntas.map((p, index) => {
      const i = pendientes.indexOf(p);
      return <div className="rounded-xl border border-slate-200 p-4" key={p.id}>
        <p className="mb-3 font-medium">{index + 1}. {p.enunciado} <span className="text-xs text-slate-500">({p.puntos} puntos)</span></p>
        <QuestionAnswer question={p} value={intento.respuestas[p.id] ?? []} onChange={() => {}} disabled intento={intento.idIntento} />
        {i >= 0 ? <Campo className="mt-3" label="Puntos concedidos" error={errors[`p${i}`]?.message}>
          <input className={CONTROL} type="number" min="0" max={p.puntos} step="0.01" {...register(`p${i}`)} />
        </Campo> : <p className="mt-3 text-sm text-sky-700">Puntaje: {intento.puntos[p.id] ?? "Pendiente"}</p>}
      </div>;
    })}
    <MensajeError>{errors.root?.message}</MensajeError>
    {pendientes.length > 0 && <>
      <Campo label="Observación (opcional)" error={errors.observacion?.message}><textarea className={CONTROL} maxLength={500} {...register("observacion")} /></Campo>
      <Btn type="submit" disabled={ocupado || !isValid}>Confirmar revisión completa</Btn>
    </>}
  </form>;
}
