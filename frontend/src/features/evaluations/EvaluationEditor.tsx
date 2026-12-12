import { useCallback, useEffect, useRef, useState } from "react";
import { ArrowDown, ArrowLeft, ArrowUp, Copy, Eye, Plus, Save, Trash2 } from "lucide-react";
import { useWatch } from "react-hook-form";
import { z } from "zod";
import { MensajeError } from "../../forms/Campo";
import { texto } from "../../forms/reglas";
import { useFormulario } from "../../forms/useFormulario";
import { Btn } from "../../app/components/Btn";
import { Modal } from "../../app/components/Modal";
import { evaluations, evaluationError, inputClass, newQuestion, QUESTION_LABELS, type Evaluation, type EvaluationDraft, type Question, type QuestionType } from "./api";
import { EvaluationBank } from "./EvaluationBank";
import { QuestionAnswer } from "./QuestionAnswer";

const localTime = (value: string) => { const d = new Date(value); return new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 16); };
const bodyOf = (d: EvaluationDraft) => JSON.stringify({ ...d, revision: 0 });

// Mismas reglas que EvaluationRequests.Guardar y EvaluationDtos.
const entre = (min: number, max: number) => z.number().int("Sin decimales").min(min, `Entre ${min} y ${max}`).max(max, `Entre ${min} y ${max}`);
const opcion = z.looseObject({ texto: texto(1, 500) });
const esquemaEvaluacion = z.looseObject({
  titulo: texto(3, 150),
  descripcion: z.string().max(1000, "Máximo 1000 caracteres").nullish(),
  instrucciones: z.string().max(4000, "Máximo 4000 caracteres").nullish(),
  apertura: z.string(), cierre: z.string(),
  duracionMinutos: entre(1, 240), intentosMaximos: entre(1, 5), parcial: entre(1, 3),
  preguntas: z.array(z.looseObject({
    enunciado: texto(1, 4000),
    seccion: z.string().max(150, "Máximo 150 caracteres").nullish(),
    formula: z.string().max(500, "Máximo 500 caracteres").nullish(),
    puntos: z.number().min(0.01, "Mínimo 0,01").max(999.99, "Máximo 999,99"),
    opciones: z.array(opcion).max(30), columnaDerecha: z.array(opcion).max(30),
  })).max(100, "Máximo 100 preguntas"),
}).superRefine((v, ctx) => {
  if (v.apertura && v.cierre && new Date(v.cierre) <= new Date(v.apertura)) {
    ctx.addIssue({ code: "custom", path: ["cierre"], message: "El cierre debe ser posterior a la apertura" });
  }
}, { when: () => true });

export function EvaluationEditor({ initial, onClose }: { initial: Evaluation; onClose: () => void }) {
  const form = useFormulario<Evaluation>(esquemaEvaluacion as unknown as z.ZodType<unknown, Evaluation>, initial);
  const draft = useWatch({ control: form.control }) as Evaluation;
  const { errors, isValid } = form.formState;
  const errorDe = (i: number) => errors.preguntas?.[i];
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [estadoGuardado, setEstadoGuardado] = useState("Borrador guardado");
  const [preview, setPreview] = useState(false);
  const [publicar, setPublicar] = useState(false);
  const [tipo, setTipo] = useState<QuestionType>("OPCION_UNICA");
  const [arrastrada, setArrastrada] = useState<number | null>(null);
  const [salir, setSalir] = useState(false);
  const [firmaGuardada, setFirmaGuardada] = useState(() => bodyOf(initial));
  const vigente = useRef(true);
  useEffect(() => { vigente.current = true; return () => { vigente.current = false; }; }, []);
  const editable = draft.estado === "BORRADOR";
  const modificado = bodyOf(draft) !== firmaGuardada;
  const editar = <K extends keyof EvaluationDraft>(key: K, value: EvaluationDraft[K]) => {
    form.setValue(key, value as never);
    void form.trigger();
    setError(null); setEstadoGuardado("Cambios pendientes");
  };
  const save = useCallback(async () => {
    if (ocupado || !editable) return null;
    if (!await form.trigger()) { setEstadoGuardado("Corrija los campos marcados para guardar"); return null; }
    setOcupado(true); setError(null); setEstadoGuardado("Guardando…");
    const firma = bodyOf(draft);
    try {
      const resultado = await evaluations.guardar(draft.idEvaluacion, draft);
      if (vigente.current) { setFirmaGuardada(firma); form.setValue("revision", resultado.revision); setEstadoGuardado("Todos los cambios guardados"); }
      return resultado;
    } catch (e) { if (vigente.current) { setError(evaluationError(e)); setEstadoGuardado("No se pudo guardar. Sus cambios siguen en pantalla."); } return null; }
    finally { if (vigente.current) setOcupado(false); }
  }, [draft, ocupado, editable, form]);
  useEffect(() => {
    if (!modificado || ocupado || error || !editable || !isValid) return;
    const timer = window.setTimeout(() => { void save(); }, 1500);
    return () => clearTimeout(timer);
  }, [modificado, ocupado, error, editable, isValid, save]);
  useEffect(() => {
    if (!modificado) return;
    const proteger = (e: BeforeUnloadEvent) => { e.preventDefault(); };
    window.addEventListener("beforeunload", proteger);
    return () => window.removeEventListener("beforeunload", proteger);
  }, [modificado]);
  const cambiarPregunta = (id: string, patch: Partial<Question>) => editar("preguntas", draft.preguntas.map(p => p.id === id ? { ...p, ...patch } : p));
  const mover = (desde: number, hasta: number) => { const nuevas = [...draft.preguntas]; const [movida] = nuevas.splice(desde, 1); nuevas.splice(hasta, 0, movida); editar("preguntas", nuevas); };
  const publicarAhora = async () => {
    const salvado = modificado ? await save() : draft;
    if (!salvado) return;
    setOcupado(true); setError(null);
    try { const resultado = await evaluations.publicar(draft.idEvaluacion); setFirmaGuardada(bodyOf(resultado)); form.reset(resultado); setPublicar(false); setEstadoGuardado("Evaluación publicada"); }
    catch (e) { setError(evaluationError(e)); } finally { setOcupado(false); }
  };
  return <section className="mx-auto max-w-5xl space-y-5 p-4 sm:p-7">
    <header className="sticky top-0 z-10 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white/95 p-4 shadow-sm backdrop-blur"><div><Btn type="button" variant="ghost" disabled={ocupado} onClick={() => modificado ? setSalir(true) : onClose()}><ArrowLeft size={16} />Evaluaciones</Btn><p role="status" className="mt-1 text-xs text-slate-600">{editable ? estadoGuardado : "Evaluación publicada · use Duplicar para crear una nueva versión"}</p></div><div className="flex flex-wrap gap-2"><Btn type="button" variant="secondary" onClick={() => setPreview(true)}><Eye size={15} />Vista previa</Btn>{editable && <><Btn type="button" variant="secondary" disabled={ocupado || !isValid} onClick={() => void save()}><Save size={15} />Guardar</Btn><Btn type="button" disabled={ocupado || !isValid || !draft.preguntas.length} onClick={() => setPublicar(true)}>Publicar o programar</Btn></>}</div></header>
    {error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-800">{error} <button className="underline" type="button" onClick={() => void save()}>Reintentar guardado</button></p>}
    <fieldset disabled={!editable} className="space-y-5">
      <div className="space-y-4 rounded-2xl border border-slate-200 bg-white p-5"><label className="block text-sm font-semibold">Título<input className={`${inputClass} mt-1 text-lg font-semibold`} required maxLength={150} value={draft.titulo} aria-invalid={!!errors.titulo} onChange={e => editar("titulo", e.target.value)} /><MensajeError>{errors.titulo?.message}</MensajeError></label><label className="block text-sm font-medium">Descripción<textarea className={`${inputClass} mt-1`} maxLength={1000} value={draft.descripcion ?? ""} onChange={e => editar("descripcion", e.target.value)} /><MensajeError>{errors.descripcion?.message}</MensajeError></label><label className="block text-sm font-medium">Instrucciones<textarea className={`${inputClass} mt-1`} maxLength={4000} value={draft.instrucciones ?? ""} onChange={e => editar("instrucciones", e.target.value)} /><MensajeError>{errors.instrucciones?.message}</MensajeError></label>
        <div className="grid gap-3 sm:grid-cols-2"><label className="text-sm font-medium">Apertura<input className={`${inputClass} mt-1`} type="datetime-local" value={localTime(draft.apertura)} onChange={e => { if (e.target.value) editar("apertura", new Date(e.target.value).toISOString()); }} /></label><label className="text-sm font-medium">Cierre<input className={`${inputClass} mt-1`} type="datetime-local" value={localTime(draft.cierre)} onChange={e => { if (e.target.value) editar("cierre", new Date(e.target.value).toISOString()); }} /><MensajeError>{errors.cierre?.message}</MensajeError></label></div>
        <p className="text-xs text-slate-500">Ingrese horas locales de su dispositivo. El plazo y la duración se validan en el servidor.</p>
        <div className="grid gap-3 sm:grid-cols-3"><label className="text-sm font-medium">Duración (minutos)<input className={`${inputClass} mt-1`} type="number" min={1} max={240} value={draft.duracionMinutos} onChange={e => editar("duracionMinutos", Number(e.target.value))} /><MensajeError>{errors.duracionMinutos?.message}</MensajeError></label><label className="text-sm font-medium">Intentos (incluye recuperación)<input className={`${inputClass} mt-1`} type="number" min={1} max={5} value={draft.intentosMaximos} onChange={e => editar("intentosMaximos", Number(e.target.value))} /><MensajeError>{errors.intentosMaximos?.message}</MensajeError></label><label className="text-sm font-medium">Parcial<select className={`${inputClass} mt-1`} value={draft.parcial} onChange={e => editar("parcial", Number(e.target.value))}>{[1, 2, 3].map(n => <option key={n}>{n}</option>)}</select></label></div>
        <label className="block text-sm font-medium">Publicación de resultados<select className={`${inputClass} mt-1`} value={draft.publicacionResultados} onChange={e => editar("publicacionResultados", e.target.value as EvaluationDraft["publicacionResultados"])}><option value="INMEDIATO">Al finalizar y completar la revisión</option><option value="AL_CIERRE">Al cerrar la evaluación y completar la revisión</option><option value="MANUAL">Cuando el docente autorice publicar</option></select></label>
        <div className="flex flex-wrap gap-4">{([['mezclarPreguntas', 'Preguntas aleatorias'], ['mezclarOpciones', 'Opciones aleatorias'], ['mostrarCorrectas', 'Mostrar soluciones al cerrar la evaluación']] as const).map(([key, label]) => <label key={key} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft[key]} onChange={e => editar(key, e.target.checked)} className="accent-sky-700" />{label}</label>)}</div>
        <p className="rounded-xl bg-sky-50 p-3 text-xs text-sky-900">Se consolida el mejor intento completamente revisado al finalizar los intentos o cerrar la evaluación. La nota se registra automáticamente en la escala académica vigente de 1 a 10.</p>
      </div>
      {draft.preguntas.map((p, index) => <article key={p.id} draggable={editable} onDragStart={() => setArrastrada(index)} onDragOver={e => e.preventDefault()} onDrop={e => { e.preventDefault(); if (arrastrada != null && editable) mover(arrastrada, index); setArrastrada(null); }} className="space-y-4 rounded-2xl border border-slate-200 border-t-sky-600 bg-white p-5 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-3"><h2 className="font-semibold text-[#143A5A]">Pregunta {index + 1} · {QUESTION_LABELS[p.tipo]}</h2>{editable && <div className="flex gap-1"><button type="button" className="rounded p-2 hover:bg-slate-100 disabled:opacity-30" aria-label={`Subir pregunta ${index + 1}`} disabled={index === 0} onClick={() => mover(index, index - 1)}><ArrowUp size={16} /></button><button type="button" className="rounded p-2 hover:bg-slate-100 disabled:opacity-30" aria-label={`Bajar pregunta ${index + 1}`} disabled={index === draft.preguntas.length - 1} onClick={() => mover(index, index + 1)}><ArrowDown size={16} /></button><button type="button" className="rounded p-2 hover:bg-slate-100" aria-label={`Duplicar pregunta ${index + 1}`} onClick={() => editar("preguntas", [...draft.preguntas.slice(0, index + 1), { ...p, id: crypto.randomUUID() }, ...draft.preguntas.slice(index + 1)])}><Copy size={16} /></button><button type="button" className="rounded p-2 text-red-700 hover:bg-red-50" aria-label={`Eliminar pregunta ${index + 1}`} onClick={() => editar("preguntas", draft.preguntas.filter(q => q.id !== p.id))}><Trash2 size={16} /></button></div>}</div>
        <label className="block text-sm font-medium">Enunciado<textarea className={`${inputClass} mt-1`} maxLength={4000} value={p.enunciado} onChange={e => cambiarPregunta(p.id, { enunciado: e.target.value })} /><MensajeError>{errorDe(index)?.enunciado?.message}</MensajeError></label>
        <div className="grid gap-3 sm:grid-cols-3"><label className="text-sm font-medium">Sección<input className={`${inputClass} mt-1`} maxLength={150} value={p.seccion ?? ""} onChange={e => cambiarPregunta(p.id, { seccion: e.target.value })} /><MensajeError>{errorDe(index)?.seccion?.message}</MensajeError></label><label className="text-sm font-medium">Puntos<input className={`${inputClass} mt-1`} type="number" min="0.01" max="999.99" step="0.01" value={p.puntos} onChange={e => cambiarPregunta(p.id, { puntos: Number(e.target.value) })} /><MensajeError>{errorDe(index)?.puntos?.message}</MensajeError></label><label className="mt-6 flex items-center gap-2 text-sm"><input type="checkbox" checked={p.obligatoria} onChange={e => cambiarPregunta(p.id, { obligatoria: e.target.checked })} />Obligatoria</label></div>
        {(p.tipo === "IMAGEN" || p.idImagen) && <label className="block text-sm font-medium">Imagen de la pregunta<input className={`${inputClass} mt-1`} type="file" accept=".png,.jpg,.jpeg,.webp" onChange={e => { const f = e.target.files?.[0]; if (f) void evaluations.imagen(draft.idEvaluacion, f).then(r => cambiarPregunta(p.id, { idImagen: r.idArchivo })).catch(e => setError(evaluationError(e))); }} />{p.idImagen && <span className="text-xs text-emerald-800">Imagen adjuntada</span>}</label>}
        {p.tipo === "FORMULA" && <label className="block text-sm font-medium">Fórmula (notación matemática de texto)<input className={`${inputClass} mt-1 font-mono`} value={p.formula ?? ""} maxLength={500} placeholder="x² + 2x + 1 = 0" onChange={e => cambiarPregunta(p.id, { formula: e.target.value })} /></label>}
        {p.opciones.length > 0 && <div className="space-y-2"><p className="text-sm font-semibold">{p.tipo === "RELACIONAR" ? "Columna izquierda" : p.tipo === "ORDENAR" ? "Elementos en el orden correcto" : "Opciones y respuestas correctas"}</p>{p.opciones.map((o, oi) => <div className="flex flex-wrap items-center gap-2" key={o.id}>{!["ORDENAR", "RELACIONAR"].includes(p.tipo) && <input aria-label={`Opción correcta ${oi + 1}`} type={p.tipo === "SELECCION_MULTIPLE" ? "checkbox" : "radio"} name={`correcta-${p.id}`} checked={p.correctas.includes(o.id)} onChange={e => cambiarPregunta(p.id, { correctas: p.tipo === "SELECCION_MULTIPLE" ? e.target.checked ? [...p.correctas, o.id] : p.correctas.filter(id => id !== o.id) : [o.id] })} />}<input aria-label={`Texto de opción ${oi + 1}`} className={inputClass} maxLength={500} value={o.texto} onChange={e => cambiarPregunta(p.id, { opciones: p.opciones.map(x => x.id === o.id ? { ...x, texto: e.target.value } : x) })} />{p.tipo === "RELACIONAR" && <select aria-label={`Relación correcta ${oi + 1}`} className={inputClass} value={p.correctas.find(c => c.startsWith(`${o.id}:`))?.split(":")[1] ?? ""} onChange={e => cambiarPregunta(p.id, { correctas: [...p.correctas.filter(c => !c.startsWith(`${o.id}:`)), `${o.id}:${e.target.value}`] })}><option value="">Relacionar con…</option>{p.columnaDerecha.map(d => <option key={d.id} value={d.id}>{d.texto}</option>)}</select>}<MensajeError>{errorDe(index)?.opciones?.[oi]?.texto?.message}</MensajeError></div>)}{p.tipo !== "VERDADERO_FALSO" && <Btn type="button" variant="ghost" size="sm" disabled={p.opciones.length >= 30} onClick={() => { const id = crypto.randomUUID(); cambiarPregunta(p.id, { opciones: [...p.opciones, { id, texto: "Nueva opción" }], correctas: p.tipo === "ORDENAR" ? [...p.correctas, id] : p.correctas }); }}>Añadir opción</Btn>}</div>}
        {p.tipo === "RELACIONAR" && <div className="space-y-2"><p className="text-sm font-semibold">Columna derecha</p>{p.columnaDerecha.map((o, i) => <div key={o.id}><input aria-label={`Texto columna derecha ${i + 1}`} className={inputClass} value={o.texto} maxLength={500} onChange={e => cambiarPregunta(p.id, { columnaDerecha: p.columnaDerecha.map(x => x.id === o.id ? { ...x, texto: e.target.value } : x) })} /><MensajeError>{errorDe(index)?.columnaDerecha?.[i]?.texto?.message}</MensajeError></div>)}<Btn type="button" variant="ghost" size="sm" onClick={() => cambiarPregunta(p.id, { columnaDerecha: [...p.columnaDerecha, { id: crypto.randomUUID(), texto: "Nueva relación" }] })}>Añadir relación</Btn></div>}
        {["RESPUESTA_CORTA", "FORMULA", "COMPLETAR"].includes(p.tipo) && <><label className="block text-sm font-medium">{p.tipo === "COMPLETAR" ? "Respuesta correcta de cada espacio, una por línea" : "Respuestas exactas aceptadas, una por línea"}<textarea className={`${inputClass} mt-1`} value={p.correctas.join("\n")} onChange={e => cambiarPregunta(p.id, { correctas: e.target.value.split("\n") })} /></label><label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={p.sensibleMayusculas} onChange={e => cambiarPregunta(p.id, { sensibleMayusculas: e.target.checked })} />Distinguir mayúsculas</label><p className="text-xs text-slate-500">Se normalizan espacios externos y Unicode. Las fórmulas se comparan por texto; las equivalencias algebraicas requieren revisión humana.</p></>}
        {["RESPUESTA_LARGA", "ARCHIVO"].includes(p.tipo) && <p className="rounded-xl bg-amber-50 p-3 text-xs text-amber-900">Requiere revisión docente antes de consolidar la nota definitiva.</p>}
      </article>)}
      {editable && <div className="space-y-3 rounded-2xl border border-dashed border-sky-300 bg-sky-50 p-5"><div className="flex flex-wrap gap-2"><select aria-label="Tipo de nueva pregunta" className={`${inputClass} flex-1`} value={tipo} onChange={e => setTipo(e.target.value as QuestionType)}>{Object.entries(QUESTION_LABELS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select><Btn type="button" disabled={draft.preguntas.length >= 100} onClick={() => editar("preguntas", [...draft.preguntas, newQuestion(tipo)])}><Plus size={16} />Añadir pregunta</Btn></div><EvaluationBank actual={draft} onImportar={preguntas => editar("preguntas", [...draft.preguntas, ...preguntas].slice(0, 100))} /><p className="text-xs text-slate-600">Las imágenes importadas requieren adjuntarse de nuevo para conservar los permisos del borrador.</p></div>}
    </fieldset>
    {preview && <Modal title="Vista previa del estudiante" size="lg" onClose={() => setPreview(false)}><h2 className="text-xl font-bold text-[#143A5A]">{draft.titulo}</h2><p className="my-3 whitespace-pre-wrap text-sm text-slate-600">{draft.instrucciones}</p>{draft.preguntas.map((p, i) => <div key={p.id} className="mt-5 rounded-xl border border-slate-200 p-4"><p className="mb-3 font-medium">{p.seccion && <span className="mb-2 block text-xs text-sky-700">{p.seccion}</span>}{i + 1}. {p.enunciado} {p.obligatoria && <span aria-label="Obligatoria">*</span>}</p><QuestionAnswer question={p} value={[]} onChange={() => {}} disabled /></div>)}</Modal>}
    {publicar && <Modal title="Publicar evaluación" onClose={() => !ocupado && setPublicar(false)}><p className="mb-4 text-sm leading-relaxed text-slate-600">El contenido publicado quedará cerrado para conservar la integridad de los intentos. Los estudiantes del curso podrán responder dentro del horario configurado.</p><Btn type="button" disabled={ocupado} onClick={() => void publicarAhora()}>Confirmar publicación</Btn></Modal>}
    {salir && <Modal title="Cambios pendientes" onClose={() => setSalir(false)}><p className="mb-4 text-sm">Guarde los cambios antes de salir del constructor.</p><div className="flex gap-2"><Btn type="button" disabled={ocupado} onClick={() => void save().then(r => { if (r) onClose(); })}>Guardar y salir</Btn><Btn type="button" variant="secondary" onClick={() => setSalir(false)}>Seguir editando</Btn></div></Modal>}
  </section>;
}
