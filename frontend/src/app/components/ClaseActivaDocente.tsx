import { ArrowRight, BookOpen, CheckCircle2, Loader2 } from "lucide-react";
import { useNavigate } from "react-router-dom";
import type { AsignacionOpcion } from "../../api/sagab";
import { temaDeMateria } from "../contextoDocente";

export function ClaseActivaDocente({ asignacion, loading, hayAsignaciones }: {
  asignacion?: AsignacionOpcion;
  loading?: boolean;
  hayAsignaciones: boolean;
}) {
  const navigate = useNavigate();
  if (loading) {
    return <div className="mb-4 flex items-center gap-2 rounded-xl border border-gray-200 bg-white px-4 py-4 text-sm text-gray-500 shadow-sm"><Loader2 size={16} className="animate-spin" />Cargando la clase activa…</div>;
  }
  if (!asignacion) {
    return <div className="mb-4 flex flex-col gap-3 rounded-xl border border-amber-200 bg-amber-50 p-4 sm:flex-row sm:items-center sm:justify-between">
      <div><p className="text-sm font-bold text-amber-950">{hayAsignaciones ? "Seleccione primero una clase" : "No tiene clases asignadas"}</p><p className="mt-0.5 text-xs text-amber-800">{hayAsignaciones ? "Elija una tarjeta en Inicio; quedará prefijada en todos los módulos." : "Secretaría debe registrar una asignación docente."}</p></div>
      {hayAsignaciones && <button type="button" onClick={() => navigate("/dashboard")} className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-[#1F4E79] px-3 py-2 text-xs font-semibold text-white hover:bg-[#163A5A]">Elegir en Inicio<ArrowRight size={14} /></button>}
    </div>;
  }
  const tema = temaDeMateria(asignacion.materia);
  return <div className={`relative mb-4 overflow-hidden rounded-xl border bg-white shadow-sm ${tema.borde}`}>
    <div className={`absolute inset-y-0 left-0 w-1.5 bg-gradient-to-b ${tema.gradiente}`} aria-hidden="true" />
    <div className="flex flex-col gap-3 p-4 pl-5 sm:flex-row sm:items-center sm:justify-between">
      <div className="flex min-w-0 items-center gap-3">
        <span className={`flex h-11 w-11 flex-shrink-0 items-center justify-center rounded-xl ${tema.suave} ${tema.texto}`}><BookOpen size={20} aria-hidden="true" /></span>
        <div className="min-w-0"><p className="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-widest text-green-700"><CheckCircle2 size={12} />Clase activa</p><p className="truncate text-base font-bold text-gray-900">{asignacion.materia}</p><p className="truncate text-xs text-gray-600">{asignacion.nivel} · Paralelo {asignacion.seccion} · {asignacion.anioLectivo}</p></div>
      </div>
      <button type="button" onClick={() => navigate("/dashboard")} className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-gray-200 bg-white px-3 py-2 text-xs font-semibold text-[#1F4E79] hover:bg-[#EAF2FB]">Cambiar clase<ArrowRight size={13} /></button>
    </div>
  </div>;
}
