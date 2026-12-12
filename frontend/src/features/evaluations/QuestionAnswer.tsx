import { useEffect, useState } from "react";
import { ArrowDown, ArrowUp, ExternalLink } from "lucide-react";
import { evaluations, evaluationError, inputClass, type StudentQuestion } from "./api";

function SecureFile({ id, imagen = false }: { id: number; imagen?: boolean }) {
  const [url, setUrl] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let vigente = true;
    void evaluations.descarga(id).then(r => {
      const resolved = new URL(r.url, window.location.origin);
      if (!["http:", "https:"].includes(resolved.protocol) || resolved.username || resolved.password) throw new Error("Enlace de archivo inválido");
      if (vigente) setUrl(resolved.toString());
    }).catch(e => { if (vigente) setError(evaluationError(e)); });
    return () => { vigente = false; };
  }, [id]);
  if (error) return <p role="alert" className="text-sm text-red-700">{error}</p>;
  return url ? <div className="my-3">{imagen && <img src={url} alt="Imagen de la pregunta" className="mb-2 max-h-80 max-w-full rounded-xl object-contain" referrerPolicy="no-referrer" />}<a href={url} target="_blank" rel="noopener noreferrer" referrerPolicy="no-referrer" className="inline-flex items-center gap-1 text-sm font-medium text-sky-800 underline"><ExternalLink size={14} aria-hidden="true" />{imagen ? "Abrir imagen" : "Descargar archivo"}</a></div> : <p role="status" className="text-xs text-slate-500">Preparando archivo…</p>;
}

export function QuestionAnswer({ question: q, value, onChange, disabled = false, intento }: {
  question: StudentQuestion; value: string[]; onChange: (value: string[]) => void; disabled?: boolean; intento?: number;
}) {
  const [error, setError] = useState<string | null>(null);
  const [subiendo, setSubiendo] = useState(false);
  const [arrastrado, setArrastrado] = useState<number | null>(null);
  const ordenar = (desde: number, hasta: number) => {
    const ids = value.length ? [...value] : q.opciones.map(o => o.id);
    const [movido] = ids.splice(desde, 1); ids.splice(hasta, 0, movido); onChange(ids);
  };
  const seleccion = ["OPCION_UNICA", "SELECCION_MULTIPLE", "VERDADERO_FALSO", "IMAGEN"].includes(q.tipo);
  return <div className="space-y-2">
    {q.formula && <pre className="overflow-x-auto rounded-xl bg-slate-50 p-3 font-mono text-sm" aria-label="Fórmula matemática">{q.formula}</pre>}
    {q.idImagen && <SecureFile id={q.idImagen} imagen />}
    {seleccion ? q.opciones.map(o => <label key={o.id} className={`flex items-center gap-3 rounded-xl border p-3 text-sm ${value.includes(o.id) ? "border-sky-500 bg-sky-50" : "border-slate-200"}`}><input type={q.tipo === "SELECCION_MULTIPLE" ? "checkbox" : "radio"} name={`pregunta-${q.id}`} value={o.id} checked={value.includes(o.id)} disabled={disabled} onChange={e => onChange(q.tipo === "SELECCION_MULTIPLE" ? e.target.checked ? [...value, o.id] : value.filter(id => id !== o.id) : [o.id])} className="h-4 w-4 accent-sky-700" /><span>{o.texto}</span></label>)
      : q.tipo === "RESPUESTA_LARGA" ? <textarea aria-label="Respuesta larga" className={`${inputClass} min-h-32`} value={value[0] ?? ""} maxLength={5000} onChange={e => onChange([e.target.value])} disabled={disabled} />
      : q.tipo === "COMPLETAR" ? <div><p className="mb-2 text-xs text-slate-500">Escriba cada espacio en una línea, siguiendo el orden del enunciado.</p><textarea aria-label="Respuestas a los espacios" className={`${inputClass} min-h-24`} value={value.join("\n")} onChange={e => onChange(e.target.value.split("\n"))} maxLength={5000} disabled={disabled} /></div>
      : q.tipo === "RELACIONAR" ? q.opciones.map(o => <label key={o.id} className="grid items-center gap-2 text-sm sm:grid-cols-2"><span>{o.texto}</span><select aria-label={`Relacionar ${o.texto}`} className={inputClass} disabled={disabled} value={value.find(v => v.startsWith(`${o.id}:`))?.split(":")[1] ?? ""} onChange={e => onChange([...value.filter(v => !v.startsWith(`${o.id}:`)), ...(e.target.value ? [`${o.id}:${e.target.value}`] : [])])}><option value="">Seleccione una relación</option>{q.columnaDerecha.map(d => <option key={d.id} value={d.id}>{d.texto}</option>)}</select></label>)
      : q.tipo === "ORDENAR" ? <div><p className="mb-2 text-xs text-slate-500">Arrastre los elementos o use las flechas para establecer el orden.</p><ol className="space-y-2">{(value.length ? value : q.opciones.map(o => o.id)).map((id, indice) => <li key={id} draggable={!disabled} onDragStart={() => setArrastrado(indice)} onDragOver={e => e.preventDefault()} onDrop={e => { e.preventDefault(); if (arrastrado != null && !disabled) ordenar(arrastrado, indice); setArrastrado(null); }} className="flex items-center gap-2 rounded-xl border border-slate-200 bg-white p-3 text-sm"><span className="text-slate-400">{indice + 1}.</span><span className="flex-1">{q.opciones.find(o => o.id === id)?.texto}</span>{!disabled && <><button type="button" aria-label={`Subir elemento ${indice + 1}`} disabled={indice === 0} onClick={() => ordenar(indice, indice - 1)} className="rounded p-1 hover:bg-slate-100 disabled:opacity-30"><ArrowUp size={16} /></button><button type="button" aria-label={`Bajar elemento ${indice + 1}`} disabled={indice === q.opciones.length - 1} onClick={() => ordenar(indice, indice + 1)} className="rounded p-1 hover:bg-slate-100 disabled:opacity-30"><ArrowDown size={16} /></button></>}</li>)}</ol>{!disabled && value.length === 0 && <button type="button" className="mt-2 text-xs font-semibold text-sky-800 underline" onClick={() => onChange(q.opciones.map(o => o.id))}>Confirmar este orden</button>}</div>
      : q.tipo === "ARCHIVO" ? <div>{value[0] && <SecureFile id={Number(value[0])} />}{!disabled && <label className="block text-sm font-medium">Adjuntar respuesta<input className={`${inputClass} mt-2`} type="file" accept=".pdf,.png,.jpg,.jpeg,.webp,.doc,.docx,.zip" disabled={subiendo || !intento} onChange={e => {
        const archivo = e.target.files?.[0]; if (!archivo || !intento) return;
        setSubiendo(true); setError(null);
        void evaluations.archivo(intento, q.id, archivo).then(r => onChange([String(r.idArchivo)])).catch(e => setError(evaluationError(e))).finally(() => setSubiendo(false));
      }} /></label>}{subiendo && <p role="status" className="text-sm">Subiendo archivo…</p>}</div>
      : <input aria-label={q.tipo === "FORMULA" ? "Respuesta de la fórmula" : "Respuesta corta"} className={inputClass} value={value[0] ?? ""} maxLength={1000} onChange={e => onChange([e.target.value])} disabled={disabled} />}
    {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
  </div>;
}
