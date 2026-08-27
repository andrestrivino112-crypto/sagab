import { useCallback, useEffect, useRef, useState } from "react";
import { AlertCircle, BookOpen, CheckCircle2, ClipboardList, Download, ExternalLink, FileDown, FilePenLine, FileText, History, Link2, Loader2, RefreshCw, Search, Send, XCircle } from "lucide-react";
import { ApiError } from "../../api/client";
import {
  estudiantes as estudiantesApi, calificaciones as calificacionesApi, recursosAcademicos as recursosApi,
  type AsignacionOpcion, type EstudianteConParalelo, type NotaBusquedaResponse,
  type RecursoAcademicoResponse, type TipoRecursoAcademico, type LibroNotaResponse,
  type ActividadNotaResponse, type SolicitudCambioNotaResponse, type EstadoSolicitudCambioNota,
} from "../../api/sagab";
import { EmptyState } from "../components/EmptyState";
import { Btn } from "../components/Btn";
import { FileUpload } from "../components/FileUpload";
import { MaterialSemanalPanel } from "../components/MaterialSemanalPanel";
import { TopBar } from "../components/TopBar";
import { Modal } from "../components/Modal";
import { Badge } from "../components/Badge";
import { useToast } from "../components/Toast";
import { useAsignaciones } from "../hooks/useAsignaciones";
import { useDebouncedSearch } from "../hooks/useDebouncedSearch";
import { esRolAdministrativo, type RolSistema } from "../../api/auth";
import { ClaseActivaDocente } from "../components/ClaseActivaDocente";

const FILAS_POR_PAGINA = 15;
const ACCEPT_RECURSOS = ".pdf,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.zip,.rar,.jpg,.jpeg,.png,.webp,.gif,.mp4,.mov,.webm,.avi,.mp3,.m4a,.wav,.ogg,.txt,.csv";

function tamanoArchivo(bytes: number | null): string {
  if (!bytes) return "—";
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function GradesView({ rol, initialMode }: {
  rol: RolSistema;
  initialMode?: "registro" | "recursos";
}) {
  const toast = useToast();
  const [modo, setModo] = useState<"consulta" | "recursos" | "registro" | "solicitudes">(
    rol === "DOCENTE" ? (initialMode ?? "registro") : "consulta");

  // React Router puede reutilizar esta misma instancia al pasar de /grades a /resources.
  // Sin esta sincronización, el botón lateral cambiaba pero quedaba visible el contenido anterior.
  useEffect(() => {
    setModo(rol === "DOCENTE" ? (initialMode ?? "registro") : "consulta");
  }, [initialMode, rol]);

  const puedeVerRecursos = !esRolAdministrativo(rol);
  const modosDisponibles = rol === "DOCENTE"
    ? (initialMode === "recursos" ? (["recursos"] as const) : (["registro"] as const))
    : (["consulta", "solicitudes"] as const);
  const { opciones: asignacionesOpciones, idAsignacion, asignacion,
    error: errorAsignaciones, loading: loadingAsignaciones } = useAsignaciones();
  const [parcial, setParcial] = useState(1);
  return (
    <div>
      <TopBar title={modo === "recursos" ? "Recursos académicos" : "Académico"} subtitle={rol === "DOCENTE"
        ? modo === "recursos" ? "Publicación de material, sílabos y enlaces para sus clases"
          : "Registro automático generado desde las actividades calificadas"
        : "Consulta académica y aprobación de solicitudes de cambio de nota"} />
      <div className="p-4 sm:p-6">
        {/* Modo */}
        {modosDisponibles.length > 1 && <div className="mb-4 flex w-full items-center gap-0.5 overflow-x-auto rounded-xl bg-gray-100 p-1 sm:w-fit" role="tablist" aria-label="Modo de calificaciones">
          {modosDisponibles.map(m => (
            <button key={m} type="button" role="tab" aria-selected={modo === m} onClick={() => setModo(m)}
              className={`min-w-max flex-1 rounded-lg px-3 py-2 text-xs font-semibold transition-all sm:flex-none sm:px-4 sm:py-1.5
                focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40
                ${modo === m ? "bg-[#1F4E79] text-white shadow-sm" : "text-gray-500 hover:text-gray-700"}`}>
              {m === "registro" ? "Registro de notas" : m === "consulta" ? "Consulta académica"
                : m === "solicitudes" ? "Solicitudes de cambios" : "Recursos"}
            </button>
          ))}
        </div>}

        {rol === "DOCENTE" && <ClaseActivaDocente asignacion={asignacion} loading={loadingAsignaciones}
          hayAsignaciones={asignacionesOpciones.length > 0} />}
        {rol === "DOCENTE" && errorAsignaciones && <div role="alert" className="mb-4 flex items-center gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700"><AlertCircle size={15} />{errorAsignaciones}</div>}

        {modo === "registro" && (
          <LibroAutomaticoDocente asignacion={asignacion} idAsignacion={idAsignacion}
            parcial={parcial} setParcial={setParcial} toast={toast} />
        )}

        {modo === "consulta" && (
          <BusquedaCalificaciones asignaciones={asignacionesOpciones} toast={toast} />
        )}

        {modo === "solicitudes" && <SolicitudesSecretaria toast={toast} />}

        {puedeVerRecursos && modo === "recursos" && <>
          {!asignacion && asignacionesOpciones.length === 0 && (
            <EmptyState icon={BookOpen} title="No tiene asignaciones de materias registradas todavía." />
          )}
          {asignacion && <RecursosAcademicosTab idAsignacion={asignacion.idAsignacion} toast={toast} />}
        </>}
      </div>
    </div>
  );
}

function fechaLegible(valor: string | null): string {
  if (!valor) return "—";
  return new Date(valor).toLocaleString("es-EC", {
    day: "2-digit", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit",
  });
}

function estadoSolicitudBadge(estado: EstadoSolicitudCambioNota) {
  if (estado === "APROBADA") return <Badge v="success"><CheckCircle2 size={12} />Aprobada</Badge>;
  if (estado === "RECHAZADA") return <Badge v="error"><XCircle size={12} />Rechazada</Badge>;
  return <Badge v="warning"><History size={12} />Pendiente</Badge>;
}

// ── Libro automático del docente: una columna por actividad calificada ──
function LibroAutomaticoDocente({ asignacion, idAsignacion, parcial, setParcial, toast }: {
  asignacion?: AsignacionOpcion;
  idAsignacion: number | "";
  parcial: number;
  setParcial: (parcial: number) => void;
  toast: ReturnType<typeof useToast>;
}) {
  const [libro, setLibro] = useState<LibroNotaResponse[]>([]);
  const [solicitudes, setSolicitudes] = useState<SolicitudCambioNotaResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [actividadSeleccionada, setActividadSeleccionada] = useState<{
    actividad: ActividadNotaResponse; fila: LibroNotaResponse;
  } | null>(null);
  const [notaNueva, setNotaNueva] = useState("");
  const [motivo, setMotivo] = useState("");
  const [enviando, setEnviando] = useState(false);
  const cargaActual = useRef(0);

  const invalidarCarga = useCallback(() => {
    cargaActual.current++;
  }, []);

  const cargar = useCallback(async () => {
    if (!idAsignacion) {
      setLibro([]);
      setSolicitudes([]);
      setError(null);
      return;
    }
    const carga = ++cargaActual.current;
    setLoading(true);
    setError(null);
    try {
      const [libroResult, solicitudesResult] = await Promise.allSettled([
        calificacionesApi.libroAutomatico(Number(idAsignacion), parcial),
        calificacionesApi.misSolicitudes(),
      ]);
      if (carga !== cargaActual.current) return;
      if (libroResult.status === "rejected") throw libroResult.reason;
      setLibro(libroResult.value);
      setSolicitudes(solicitudesResult.status === "fulfilled" ? solicitudesResult.value : []);
      if (solicitudesResult.status === "rejected") {
        setError("Las notas se cargaron, pero no se pudo actualizar el historial de solicitudes.");
      }
    } catch (e) {
      if (carga !== cargaActual.current) return;
      setLibro([]);
      setError(e instanceof ApiError ? e.message : "No se pudo cargar el registro automático de notas.");
    } finally {
      if (carga === cargaActual.current) setLoading(false);
    }
  }, [idAsignacion, parcial]);

  useEffect(() => {
    setLibro([]);
    setActividadSeleccionada(null);
    void cargar();
    return invalidarCarga;
  }, [cargar, invalidarCarga]);

  const abrirSolicitud = (fila: LibroNotaResponse, actividad: ActividadNotaResponse) => {
    if (actividad.idEntrega == null || actividad.nota == null || actividad.solicitudPendiente) return;
    setActividadSeleccionada({ fila, actividad });
    setNotaNueva("");
    setMotivo("");
  };

  const enviarSolicitud = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!actividadSeleccionada?.actividad.idEntrega) return;
    const nota = Number(notaNueva);
    if (!Number.isFinite(nota) || nota < 1 || nota > 10 || motivo.trim().length < 10) return;
    setEnviando(true);
    try {
      await calificacionesApi.solicitarCambio(
        actividadSeleccionada.actividad.idEntrega, nota, motivo.trim());
      toast.success("Solicitud enviada a Secretaría");
      window.dispatchEvent(new CustomEvent("sagab:notificaciones-actualizadas"));
      setActividadSeleccionada(null);
      await cargar();
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : "No se pudo enviar la solicitud.");
    } finally {
      setEnviando(false);
    }
  };

  const actividades = libro[0]?.actividades ?? [];
  const solicitudPendiente = actividadSeleccionada?.actividad.nota != null
    && Number(notaNueva) === actividadSeleccionada.actividad.nota;

  return (
    <div className="space-y-4">
      <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
        <div className="flex flex-col items-stretch gap-3 sm:flex-row sm:items-end sm:justify-end">
          <div className="flex flex-col gap-1">
            <label className="text-[10px] font-semibold uppercase tracking-widest text-gray-600">Parcial</label>
            <select value={parcial} onChange={e => setParcial(Number(e.target.value))}
              className="rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/30">
              {[1, 2, 3].map(p => <option key={p} value={p}>Parcial {p}</option>)}
            </select>
          </div>
          <Btn variant="secondary" onClick={() => void cargar()} disabled={loading || !idAsignacion}>
            <RefreshCw size={14} className={loading ? "animate-spin" : ""} />Actualizar
          </Btn>
        </div>
        <p className="mt-3 text-xs leading-relaxed text-gray-500">
          Las notas aparecen automáticamente al calificar las actividades en Deberes. Una nota ya registrada
          solo se modifica mediante una solicitud justificada a Secretaría.
        </p>
      </div>

      {error && <div role="alert" className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
        <AlertCircle size={15} className="mt-0.5 flex-shrink-0" />{error}
      </div>}
      {loading && <div className="rounded-xl border border-gray-200 bg-white p-8 text-center text-sm text-gray-600">
        <Loader2 size={18} className="mr-2 inline-block animate-spin" />Cargando estudiantes y actividades…
      </div>}
      {!loading && !asignacion && (
        <EmptyState icon={BookOpen} title="Seleccione una clase en Inicio para consultar las notas." />
      )}
      {!loading && idAsignacion && libro.length === 0 && !error && (
        <EmptyState icon={ClipboardList} title="No existen estudiantes matriculados en esta clase." />
      )}

      {!loading && libro.length > 0 && <>
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          <div className="rounded-xl border border-blue-100 bg-blue-50 p-3"><p className="text-[10px] font-semibold uppercase text-blue-700">Curso y paralelo</p><p className="mt-1 text-sm font-bold text-[#1F4E79]">{libro[0].curso} · {libro[0].paralelo}</p></div>
          <div className="rounded-xl border border-violet-100 bg-violet-50 p-3"><p className="text-[10px] font-semibold uppercase text-violet-700">Materia</p><p className="mt-1 text-sm font-bold text-violet-900">{libro[0].materia}</p></div>
          <div className="rounded-xl border border-amber-100 bg-amber-50 p-3"><p className="text-[10px] font-semibold uppercase text-amber-700">Parcial</p><p className="mt-1 text-sm font-bold text-amber-900">Parcial {parcial}</p></div>
          <div className="rounded-xl border border-emerald-100 bg-emerald-50 p-3"><p className="text-[10px] font-semibold uppercase text-emerald-700">Estudiantes</p><p className="mt-1 text-sm font-bold text-emerald-900">{libro.length}</p></div>
        </div>

        <div className="space-y-3 md:hidden">
          {libro.map(fila => <article key={fila.idEstudiante} className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
            <div className="flex items-start justify-between gap-3 border-b border-gray-100 pb-3">
              <div><p className="font-semibold text-gray-900">{fila.estudiante}</p><p className="text-xs text-gray-500">{fila.curso} · {fila.paralelo} · Parcial {fila.parcial}</p></div>
              <span className={`rounded-lg px-2.5 py-1 text-sm font-bold ${fila.promedio == null ? "bg-gray-100 text-gray-500" : fila.promedio < 7 ? "bg-red-100 text-red-700" : "bg-green-100 text-green-800"}`}>
                {fila.promedio == null ? "—" : fila.promedio.toFixed(2)}
              </span>
            </div>
            <div className="mt-3 space-y-2">
              {fila.actividades.map(actividad => <div key={actividad.idTarea} className="flex items-center justify-between gap-3 rounded-lg bg-gray-50 px-3 py-2">
                <div className="min-w-0"><p className="truncate text-xs font-medium text-gray-800">{actividad.titulo}</p><p className="text-[11px] text-gray-500">Sobre {actividad.puntaje} · {actividad.estado === "REVISADO" ? "Calificada" : actividad.estado === "ENTREGADO" ? "Entregada" : "Pendiente"}</p></div>
                <div className="flex items-center gap-2">
                  <span className="font-bold text-[#1F4E79]">{actividad.nota ?? "—"}</span>
                  {actividad.solicitudPendiente ? <Badge v="warning">En revisión</Badge> : actividad.nota != null && actividad.idEntrega != null ?
                    <button type="button" onClick={() => abrirSolicitud(fila, actividad)} className="rounded-md p-1.5 text-[#2E75B6] hover:bg-blue-100" aria-label={`Solicitar cambio de ${actividad.titulo}`}><FilePenLine size={15} /></button> : null}
                </div>
              </div>)}
            </div>
          </article>)}
        </div>

        <div className="hidden overflow-hidden rounded-xl border border-gray-200 bg-white shadow-sm md:block">
          <div className="overflow-x-auto">
            <table className="min-w-full text-sm">
              <thead><tr className="border-b border-gray-200 bg-[#F5F7FA]">
                <th className="sticky left-0 z-[1] min-w-56 bg-[#F5F7FA] px-4 py-3 text-left text-xs font-semibold uppercase tracking-wide text-gray-500">Estudiante</th>
                {actividades.map(a => <th key={a.idTarea} className="min-w-40 px-3 py-3 text-center text-xs font-semibold text-gray-500"><span className="block max-w-44 truncate" title={a.titulo}>{a.titulo}</span><span className="font-normal">Sobre {a.puntaje}</span></th>)}
                <th className="px-4 py-3 text-center text-xs font-semibold uppercase tracking-wide text-gray-500">Promedio</th>
              </tr></thead>
              <tbody>{libro.map((fila, idx) => <tr key={fila.idEstudiante} className="border-b border-gray-100">
                <td className={`sticky left-0 px-4 py-3 ${idx % 2 ? "bg-[#FAFBFC]" : "bg-white"}`}><p className="font-medium text-gray-900">{fila.estudiante}</p><p className="text-[11px] text-gray-500">{fila.curso} · {fila.paralelo} · P{fila.parcial}</p></td>
                {fila.actividades.map(actividad => <td key={actividad.idTarea} className={`px-3 py-3 text-center ${idx % 2 ? "bg-[#FAFBFC]" : "bg-white"}`}>
                  <div className="flex items-center justify-center gap-1.5">
                    <span className={`inline-flex min-w-10 justify-center rounded-lg px-2 py-1 font-bold ${actividad.nota == null ? "bg-gray-100 text-gray-400" : actividad.nota < 7 ? "bg-red-100 text-red-700" : "bg-blue-100 text-blue-800"}`}>{actividad.nota ?? "—"}</span>
                    {actividad.solicitudPendiente ? <Badge v="warning">Solicitada</Badge> : actividad.nota != null && actividad.idEntrega != null ?
                      <button type="button" onClick={() => abrirSolicitud(fila, actividad)} className="rounded-md p-1.5 text-[#2E75B6] hover:bg-blue-50" title="Solicitar cambio de nota"><FilePenLine size={14} /></button> : null}
                  </div>
                </td>)}
                <td className={`px-4 py-3 text-center ${idx % 2 ? "bg-[#FAFBFC]" : "bg-white"}`}><span className={`inline-flex min-w-14 justify-center rounded-lg px-2 py-1 font-bold ${fila.promedio == null ? "bg-gray-100 text-gray-500" : fila.promedio < 7 ? "bg-red-100 text-red-700" : "bg-green-100 text-green-800"}`}>{fila.promedio == null ? "—" : fila.promedio.toFixed(2)}</span></td>
              </tr>)}</tbody>
            </table>
          </div>
        </div>
      </>}

      <section className="rounded-xl border border-gray-200 bg-white shadow-sm">
        <div className="border-b border-gray-100 px-4 py-3"><h3 className="text-sm font-semibold text-gray-900">Mis solicitudes de cambio</h3><p className="text-xs text-gray-500">Seguimiento de las decisiones tomadas por Secretaría.</p></div>
        {solicitudes.length === 0 ? <p className="px-4 py-6 text-center text-sm text-gray-500">No ha enviado solicitudes.</p> :
          <div className="divide-y divide-gray-100">{solicitudes.map(s => <div key={s.idSolicitud} className="grid gap-2 px-4 py-3 sm:grid-cols-[minmax(0,1fr)_auto]">
            <div><div className="flex flex-wrap items-center gap-2"><p className="text-sm font-semibold text-gray-900">{s.actividad} · {s.estudiante}</p>{estadoSolicitudBadge(s.estado)}</div><p className="mt-1 text-xs text-gray-500">{s.materia} · {s.curso} · Parcial {s.parcial} · {s.notaActual} → {s.notaSolicitada}</p><p className="mt-1 text-xs text-gray-700">Motivo: {s.motivo}</p>{s.respuesta && <p className="mt-1 text-xs font-medium text-[#1F4E79]">Respuesta: {s.respuesta}</p>}</div>
            <p className="text-[11px] text-gray-500 sm:text-right">{fechaLegible(s.solicitadoEn)}</p>
          </div>)}</div>}
      </section>

      {actividadSeleccionada && <Modal title="Solicitar cambio de nota" onClose={() => !enviando && setActividadSeleccionada(null)}>
        <form onSubmit={enviarSolicitud} className="space-y-4">
          <div className="rounded-lg bg-blue-50 p-3 text-sm"><p className="font-semibold text-[#1F4E79]">{actividadSeleccionada.actividad.titulo}</p><p className="mt-1 text-xs text-blue-800">{actividadSeleccionada.fila.estudiante} · {actividadSeleccionada.fila.curso} · Parcial {parcial}</p><p className="mt-2">Nota actual: <strong>{actividadSeleccionada.actividad.nota}</strong></p></div>
          <div><label className="mb-1 block text-xs font-semibold text-gray-700">Nueva nota solicitada *</label><input type="number" min="1" max="10" step="0.01" required value={notaNueva} onChange={e => setNotaNueva(e.target.value)} className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-blue-100" /></div>
          <div><label className="mb-1 block text-xs font-semibold text-gray-700">Razón del cambio *</label><textarea required minLength={10} maxLength={500} rows={4} value={motivo} onChange={e => setMotivo(e.target.value)} placeholder="Explique claramente por qué debe corregirse esta nota…" className="w-full resize-y rounded-lg border border-gray-300 px-3 py-2 text-sm outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-blue-100" /><p className="mt-1 text-right text-[11px] text-gray-500">{motivo.length}/500 · mínimo 10 caracteres</p></div>
          {solicitudPendiente && <p role="alert" className="text-xs text-red-600">La nueva nota debe ser diferente de la actual.</p>}
          <div className="flex justify-end gap-2"><Btn type="button" variant="secondary" onClick={() => setActividadSeleccionada(null)} disabled={enviando}>Cancelar</Btn><Btn disabled={enviando || motivo.trim().length < 10 || !notaNueva || solicitudPendiente}>{enviando ? <Loader2 size={14} className="animate-spin" /> : <Send size={14} />}Enviar a Secretaría</Btn></div>
        </form>
      </Modal>}
    </div>
  );
}

// ── Bandeja de Secretaría para aprobar o rechazar correcciones ──────────
function SolicitudesSecretaria({ toast }: { toast: ReturnType<typeof useToast> }) {
  const [filtro, setFiltro] = useState<EstadoSolicitudCambioNota | "">("PENDIENTE");
  const [solicitudes, setSolicitudes] = useState<SolicitudCambioNotaResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [seleccion, setSeleccion] = useState<SolicitudCambioNotaResponse | null>(null);
  const [decision, setDecision] = useState<"APROBAR" | "RECHAZAR">("APROBAR");
  const [respuesta, setRespuesta] = useState("");
  const [resolviendo, setResolviendo] = useState(false);

  const cargar = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setSolicitudes(await calificacionesApi.solicitudesSecretaria(filtro || undefined));
    } catch (e) {
      setSolicitudes([]);
      setError(e instanceof ApiError ? e.message : "No se pudieron cargar las solicitudes.");
    } finally { setLoading(false); }
  }, [filtro]);
  useEffect(() => { void cargar(); }, [cargar]);

  const abrir = (solicitud: SolicitudCambioNotaResponse, proximaDecision: "APROBAR" | "RECHAZAR") => {
    setSeleccion(solicitud);
    setDecision(proximaDecision);
    setRespuesta("");
  };

  const resolver = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!seleccion || (decision === "RECHAZAR" && !respuesta.trim())) return;
    setResolviendo(true);
    try {
      await calificacionesApi.resolverSolicitud(seleccion.idSolicitud, decision, respuesta.trim() || undefined);
      toast.success(decision === "APROBAR" ? "Cambio de nota aprobado y aplicado" : "Solicitud rechazada");
      window.dispatchEvent(new CustomEvent("sagab:notificaciones-actualizadas"));
      setSeleccion(null);
      await cargar();
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : "No se pudo resolver la solicitud.");
    } finally { setResolviendo(false); }
  };

  return <div className="space-y-4">
    <div className="flex flex-col gap-3 rounded-xl border border-gray-200 bg-white p-4 shadow-sm sm:flex-row sm:items-end sm:justify-between">
      <div><h2 className="font-semibold text-gray-900">Solicitudes de cambio de nota</h2><p className="mt-1 text-xs text-gray-500">Revise la justificación antes de aprobar o rechazar. Cada decisión notifica al docente.</p></div>
      <div className="flex items-end gap-2"><div><label className="mb-1 block text-[10px] font-semibold uppercase tracking-widest text-gray-600">Estado</label><select value={filtro} onChange={e => setFiltro(e.target.value as EstadoSolicitudCambioNota | "")} className="rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm"><option value="">Todas</option><option value="PENDIENTE">Pendientes</option><option value="APROBADA">Aprobadas</option><option value="RECHAZADA">Rechazadas</option></select></div><Btn variant="secondary" onClick={() => void cargar()} disabled={loading}><RefreshCw size={14} className={loading ? "animate-spin" : ""} />Actualizar</Btn></div>
    </div>
    {error && <div role="alert" className="flex items-center gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700"><AlertCircle size={15} />{error}</div>}
    {loading && <div className="rounded-xl border border-gray-200 bg-white p-8 text-center text-sm text-gray-600"><Loader2 size={18} className="mr-2 inline-block animate-spin" />Cargando solicitudes…</div>}
    {!loading && solicitudes.length === 0 && !error && <EmptyState icon={CheckCircle2} title={filtro === "PENDIENTE" ? "No hay solicitudes pendientes." : "No hay solicitudes para este filtro."} />}
    {!loading && solicitudes.length > 0 && <div className="grid gap-3 lg:grid-cols-2">{solicitudes.map(s => <article key={s.idSolicitud} className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-2"><div><p className="font-semibold text-gray-900">{s.estudiante}</p><p className="text-xs text-gray-500">{s.actividad} · {s.materia}</p></div>{estadoSolicitudBadge(s.estado)}</div>
      <div className="my-3 grid grid-cols-3 gap-2 rounded-lg bg-gray-50 p-3 text-center"><div><p className="text-[10px] uppercase text-gray-500">Actual</p><p className="text-lg font-bold text-gray-700">{s.notaActual}</p></div><div className="self-center text-gray-400">→</div><div><p className="text-[10px] uppercase text-gray-500">Solicitada</p><p className="text-lg font-bold text-[#1F4E79]">{s.notaSolicitada}</p></div></div>
      <p className="text-xs text-gray-500">{s.curso} · Parcial {s.parcial} · Docente: {s.solicitadoPor}</p><p className="mt-2 rounded-lg border border-amber-100 bg-amber-50 p-2.5 text-sm text-amber-950"><strong>Motivo:</strong> {s.motivo}</p>
      {s.respuesta && <p className="mt-2 text-xs text-gray-700"><strong>Respuesta:</strong> {s.respuesta}</p>}<p className="mt-2 text-[11px] text-gray-500">Solicitada: {fechaLegible(s.solicitadoEn)}{s.resueltoEn ? ` · Resuelta: ${fechaLegible(s.resueltoEn)}` : ""}</p>
      {s.estado === "PENDIENTE" && <div className="mt-4 flex flex-col gap-2 sm:flex-row sm:justify-end"><Btn variant="secondary" onClick={() => abrir(s, "RECHAZAR")}><XCircle size={14} />Rechazar</Btn><Btn onClick={() => abrir(s, "APROBAR")}><CheckCircle2 size={14} />Aprobar cambio</Btn></div>}
    </article>)}</div>}
    {seleccion && <Modal title={decision === "APROBAR" ? "Aprobar cambio de nota" : "Rechazar solicitud"} onClose={() => !resolviendo && setSeleccion(null)}>
      <form onSubmit={resolver} className="space-y-4"><div className={`rounded-lg p-3 text-sm ${decision === "APROBAR" ? "bg-green-50 text-green-900" : "bg-red-50 text-red-900"}`}><p className="font-semibold">{seleccion.estudiante} · {seleccion.actividad}</p><p className="mt-1">Nota: <strong>{seleccion.notaActual} → {seleccion.notaSolicitada}</strong></p>{decision === "APROBAR" && <p className="mt-2 text-xs">Al aprobar, la nota se actualizará inmediatamente y se notificará al estudiante y su representante.</p>}</div><div><label className="mb-1 block text-xs font-semibold text-gray-700">{decision === "RECHAZAR" ? "Razón del rechazo *" : "Respuesta para el docente (opcional)"}</label><textarea rows={4} required={decision === "RECHAZAR"} maxLength={500} value={respuesta} onChange={e => setRespuesta(e.target.value)} className="w-full resize-y rounded-lg border border-gray-300 px-3 py-2 text-sm outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-blue-100" /></div><div className="flex justify-end gap-2"><Btn type="button" variant="secondary" onClick={() => setSeleccion(null)} disabled={resolviendo}>Cancelar</Btn><Btn disabled={resolviendo || (decision === "RECHAZAR" && !respuesta.trim())}>{resolviendo ? <Loader2 size={14} className="animate-spin" /> : decision === "APROBAR" ? <CheckCircle2 size={14} /> : <XCircle size={14} />}{decision === "APROBAR" ? "Confirmar aprobación" : "Confirmar rechazo"}</Btn></div></form>
    </Modal>}
  </div>;
}

// ── Recursos académicos (sílabo, formatos, link de clase) de una asignación ─
function RecursosAcademicosTab({ idAsignacion, toast }: { idAsignacion: number; toast: ReturnType<typeof useToast> }) {
  const [recursos, setRecursos] = useState<RecursoAcademicoResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [confirmacion, setConfirmacion] = useState<string | null>(null);
  const cargaActual = useRef(0);
  const asignacionActual = useRef(idAsignacion);

  const [tipoArchivo, setTipoArchivo] = useState<Exclude<TipoRecursoAcademico, "LINK_CLASE">>("SILABO");
  const [nombreArchivo, setNombreArchivo] = useState("");
  const [archivo, setArchivo] = useState<File | null>(null);
  const [subiendoArchivo, setSubiendoArchivo] = useState(false);

  const [nombreLink, setNombreLink] = useState("");
  const [urlLink, setUrlLink] = useState("");
  const [publicandoLink, setPublicandoLink] = useState(false);

  const invalidarCarga = useCallback(() => {
    cargaActual.current++;
  }, []);

  const cargar = useCallback(async (): Promise<boolean> => {
    const numeroCarga = ++cargaActual.current;
    setLoading(true);
    setError(null);
    try {
      const lista = await recursosApi.porAsignacion(idAsignacion);
      if (numeroCarga !== cargaActual.current) return false;
      setRecursos(lista);
      return true;
    } catch (e) {
      if (numeroCarga !== cargaActual.current) return false;
      setError(e instanceof ApiError ? e.message : "No se pudieron cargar los recursos de esta asignación.");
      return false;
    } finally {
      if (numeroCarga === cargaActual.current) setLoading(false);
    }
  }, [idAsignacion]);

  useEffect(() => {
    invalidarCarga();
    asignacionActual.current = idAsignacion;
    setRecursos([]);
    setError(null);
    setConfirmacion(null);
    setTipoArchivo("SILABO");
    setNombreArchivo("");
    setArchivo(null);
    setNombreLink("");
    setUrlLink("");
    void cargar();
    return invalidarCarga;
  }, [cargar, idAsignacion, invalidarCarga]);

  const refrescarTrasGuardar = async (asignacionObjetivo: number, mensaje: string) => {
    const actualizado = await cargar();
    if (!actualizado && asignacionActual.current === asignacionObjetivo) toast.error(mensaje);
  };

  const subirArchivo = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!archivo || !nombreArchivo.trim()) return;
    setSubiendoArchivo(true);
    try {
      const asignacionObjetivo = idAsignacion;
      const nombreGuardado = nombreArchivo.trim();
      const publicado = await recursosApi.subirArchivo(asignacionObjetivo, tipoArchivo, nombreGuardado, archivo);
      if (asignacionActual.current !== asignacionObjetivo) return;
      setRecursos(prev => [publicado, ...prev.filter(r => r.idRecurso !== publicado.idRecurso)]);
      toast.success("Recurso publicado correctamente");
      setConfirmacion(`“${nombreGuardado}” quedó publicado correctamente.`);
      setNombreArchivo(""); setArchivo(null);
      await refrescarTrasGuardar(asignacionObjetivo,
        "El recurso se publicó, pero no se pudo actualizar el listado. No vuelva a publicarlo; reintente la carga.");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo publicar el recurso.");
    } finally {
      setSubiendoArchivo(false);
    }
  };

  const publicarLink = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!nombreLink.trim() || !urlLink.trim()) return;
    setPublicandoLink(true);
    try {
      const asignacionObjetivo = idAsignacion;
      const nombreGuardado = nombreLink.trim();
      const publicado = await recursosApi.crearLink(asignacionObjetivo, nombreGuardado, urlLink.trim());
      if (asignacionActual.current !== asignacionObjetivo) return;
      setRecursos(prev => [publicado, ...prev.filter(r => r.idRecurso !== publicado.idRecurso)]);
      toast.success("Link de clase publicado correctamente");
      setConfirmacion(`“${nombreGuardado}” quedó publicado correctamente.`);
      setNombreLink(""); setUrlLink("");
      await refrescarTrasGuardar(asignacionObjetivo,
        "El enlace se publicó, pero no se pudo actualizar el listado. No vuelva a publicarlo; reintente la carga.");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo publicar el link.");
    } finally {
      setPublicandoLink(false);
    }
  };

  const descargar = async (idRecurso: number) => {
    try {
      const { url } = await recursosApi.urlDescarga(idRecurso);
      window.open(url, "_blank", "noopener,noreferrer");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo generar el enlace de descarga.");
    }
  };

  return (
    <div className="space-y-6">
    {confirmacion && (
      <div role="status" className="flex items-start gap-2 rounded-lg border border-green-200 bg-green-50 px-3 py-2.5 text-sm text-[#2E7D32]">
        <CheckCircle2 size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />{confirmacion}
      </div>
    )}
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
      <div className="space-y-4">
        <form onSubmit={subirArchivo} className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 space-y-3">
          <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest">Publicar recurso académico</p>
          <div className="flex flex-col gap-3 sm:flex-row">
            <div className="flex-1">
              <label htmlFor="recurso-tipo" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Tipo</label>
              <select id="recurso-tipo" value={tipoArchivo} onChange={e => setTipoArchivo(e.target.value as typeof tipoArchivo)}
                className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6] bg-white">
                <option value="SILABO">Sílabo</option>
                <option value="FORMATO">Formato</option>
              </select>
            </div>
            <div className="flex-1">
              <label htmlFor="recurso-nombre" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Nombre</label>
              <input id="recurso-nombre" value={nombreArchivo} onChange={e => setNombreArchivo(e.target.value)} required maxLength={150}
                placeholder="Ej. Sílabo 2026"
                className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
            </div>
          </div>
          <FileUpload accept={ACCEPT_RECURSOS} maxSizeMb={100} value={archivo} onFileSelected={setArchivo}
            disabled={subiendoArchivo} label="PDF, Office, imagen, video, audio, ZIP/RAR, TXT o CSV (máx. 100 MB)" />
          <Btn disabled={subiendoArchivo || !archivo || !nombreArchivo.trim()}>
            {subiendoArchivo ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Send size={14} aria-hidden="true" />}
            Publicar
          </Btn>
        </form>

        <form onSubmit={publicarLink} className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 space-y-3">
          <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest">Publicar link de clase virtual</p>
          <div>
            <label htmlFor="link-nombre" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Nombre</label>
            <input id="link-nombre" value={nombreLink} onChange={e => setNombreLink(e.target.value)} required maxLength={150}
              placeholder="Ej. Clase virtual — Zoom"
              className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
          </div>
          <div>
            <label htmlFor="link-url" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">URL</label>
            <input id="link-url" type="url" value={urlLink} onChange={e => setUrlLink(e.target.value)} required
              placeholder="https://…"
              className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
          </div>
          <Btn disabled={publicandoLink || !nombreLink.trim() || !urlLink.trim()}>
            {publicandoLink ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Link2 size={14} aria-hidden="true" />}
            Publicar link
          </Btn>
        </form>
      </div>

      <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
        <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest px-4 pt-4 pb-2">Recursos publicados</p>
        {error && (
          <div role="alert" className="mx-4 mb-3 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
            <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />{error}
          </div>
        )}
        {loading && <div className="px-4 pb-4 text-sm text-gray-600"><Loader2 size={16} className="animate-spin inline-block mr-2" aria-hidden="true" />Cargando…</div>}
        {!loading && recursos.filter(r => r.tipo !== "MATERIAL").length === 0 && !error && (
          <div className="px-4 pb-4"><EmptyState icon={FileText} title="Todavía no hay recursos publicados para esta asignación." /></div>
        )}
        {!loading && recursos.some(r => r.tipo !== "MATERIAL") && (
          <ul className="divide-y divide-gray-100">
            {recursos.filter(r => r.tipo !== "MATERIAL").map(r => (
              <li key={r.idRecurso} className="px-4 py-3 flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-sm font-medium text-[#1A1A1A] truncate">{r.nombre}</p>
                  <p className="text-[11px] text-gray-500">
                    {r.tipo === "SILABO" ? "Sílabo" : r.tipo === "FORMATO" ? "Formato" : "Link de clase"}
                    {" · "}{new Date(r.creadoEn).toLocaleDateString("es-EC", { day:"2-digit", month:"short", year:"numeric" })}
                  </p>
                  <p className="text-[11px] text-gray-500">{r.materia} · {r.paralelo} · {r.docente}</p>
                  {r.tipo !== "LINK_CLASE" && (
                    <p className="text-[11px] text-gray-500 truncate">{r.archivoNombreOriginal ?? r.nombre} · {r.archivoMimeType ?? "Tipo no disponible"} · {tamanoArchivo(r.archivoTamanoBytes)}</p>
                  )}
                </div>
                {r.tipo === "LINK_CLASE" && r.urlExterna ? (
                  <a href={r.urlExterna} target="_blank" rel="noopener noreferrer"
                    className="inline-flex items-center gap-1 text-xs font-medium text-[#2E75B6] hover:underline flex-shrink-0">
                    <ExternalLink size={12} aria-hidden="true" />Abrir
                  </a>
                ) : (
                  <button type="button" onClick={() => descargar(r.idRecurso)}
                    className="inline-flex items-center gap-1 text-xs font-medium text-[#2E75B6] hover:underline flex-shrink-0 focus:outline-none">
                    <Download size={12} aria-hidden="true" />Descargar
                  </button>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>

    <div>
      <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest mb-3">Material de la semana</p>
      <MaterialSemanalPanel idAsignacion={idAsignacion} materiales={recursos.filter(r => r.tipo === "MATERIAL")}
        onChanged={cargar} toast={toast} />
    </div>
    </div>
  );
}

// ── Búsqueda avanzada (estudiante, curso, materia, parcial) ────────────────
function BusquedaCalificaciones({ asignaciones, toast }: {
  asignaciones: AsignacionOpcion[]; toast: ReturnType<typeof useToast>;
}) {
  const dedupe = (items: { id: number; label: string }[]): { id: number; label: string }[] => {
    const seen = new Map<number, string>();
    items.forEach(i => { if (!seen.has(i.id)) seen.set(i.id, i.label); });
    return Array.from(seen, ([id, label]) => ({ id, label }));
  };
  const paralelosOp = dedupe(asignaciones.map(a => ({ id: a.idParalelo, label: a.paralelo })));
  const materiasOp = dedupe(asignaciones.map(a => ({ id: a.idMateria, label: a.materia })));

  const [idParalelo, setIdParalelo] = useState<number | "">("");
  const [idMateria, setIdMateria] = useState<number | "">("");
  const [parcial, setParcial] = useState<number | "">("");
  const [queryEstudiante, setQueryEstudiante] = useState("");
  const [estudianteSel, setEstudianteSel] = useState<EstudianteConParalelo | null>(null);
  const resultadosEstudianteApi = useDebouncedSearch(queryEstudiante, estudiantesApi.buscar);
  const resultadosEstudiante = estudianteSel ? [] : resultadosEstudianteApi;

  const [resultados, setResultados] = useState<NotaBusquedaResponse[]>([]);
  const [buscando, setBuscando] = useState(false);
  const [buscado, setBuscado] = useState(false);
  const [orden, setOrden] = useState<{ campo: "estudiante" | "promedio"; asc: boolean }>({ campo: "estudiante", asc: true });
  const [pagina, setPagina] = useState(1);

  const buscar = async () => {
    setBuscando(true);
    setBuscado(true);
    try {
      const r = await calificacionesApi.buscar({
        idEstudiante: estudianteSel?.id,
        idParalelo: idParalelo || undefined,
        idMateria: idMateria || undefined,
        parcial: parcial || undefined,
      });
      setResultados(r);
      setPagina(1);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : "No se pudo completar la búsqueda.");
    } finally {
      setBuscando(false);
    }
  };

  const [generandoPapeletaId, setGenerandoPapeletaId] = useState<number | null>(null);

  const generarPapeleta = async (r: NotaBusquedaResponse) => {
    setGenerandoPapeletaId(r.idCalificacion);
    try {
      const blob = await calificacionesApi.papeleta(r.idEstudiante);
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `papeleta-${r.estudiante.replace(/\s+/g, "-").toLowerCase()}.pdf`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : "No se pudo generar la papeleta.");
    } finally {
      setGenerandoPapeletaId(null);
    }
  };

  const filas = [...resultados].sort((a, b) => {
    const dir = orden.asc ? 1 : -1;
    if (orden.campo === "estudiante") return a.estudiante.localeCompare(b.estudiante) * dir;
    return (a.promedio - b.promedio) * dir;
  });
  const totalPaginas = Math.max(1, Math.ceil(filas.length / FILAS_POR_PAGINA));
  const filasPagina = filas.slice((pagina - 1) * FILAS_POR_PAGINA, pagina * FILAS_POR_PAGINA);
  const ordenarPor = (campo: "estudiante" | "promedio") =>
    setOrden(o => o.campo === campo ? { campo, asc: !o.asc } : { campo, asc: true });

  const selectCls = "border border-gray-300 rounded-lg px-3 py-1.5 text-sm text-[#1A1A1A] focus:outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6] bg-white";

  return (
    <div>
      <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 mb-4">
        <div className="grid grid-cols-1 items-end gap-3 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-5">
          <div className="flex flex-col gap-1 relative">
            <label className="text-[10px] font-semibold text-gray-600 uppercase tracking-widest">Estudiante</label>
            <input value={estudianteSel ? estudianteSel.nombreCompleto : queryEstudiante}
              onChange={e => { setEstudianteSel(null); setQueryEstudiante(e.target.value); }}
              placeholder="Buscar por nombre…" className={selectCls} />
            {resultadosEstudiante.length > 0 && !estudianteSel && (
              <ul className="absolute z-10 top-full mt-1 w-full bg-white border border-gray-200 rounded-lg shadow-lg max-h-48 overflow-y-auto">
                {resultadosEstudiante.map(r => (
                  <li key={r.id}>
                    <button onClick={() => setEstudianteSel(r)}
                      className="w-full text-left px-3 py-2 text-sm hover:bg-[#EAF2FB]">{r.nombreCompleto}</button>
                  </li>
                ))}
              </ul>
            )}
          </div>
          <div className="flex flex-col gap-1">
            <label className="text-[10px] font-semibold text-gray-600 uppercase tracking-widest">Curso</label>
            <select value={idParalelo} onChange={e => setIdParalelo(e.target.value ? Number(e.target.value) : "")} className={selectCls}>
              <option value="">Todos</option>
              {paralelosOp.map(o => <option key={o.id} value={o.id}>{o.label}</option>)}
            </select>
          </div>
          <div className="flex flex-col gap-1">
            <label className="text-[10px] font-semibold text-gray-600 uppercase tracking-widest">Materia</label>
            <select value={idMateria} onChange={e => setIdMateria(e.target.value ? Number(e.target.value) : "")} className={selectCls}>
              <option value="">Todas</option>
              {materiasOp.map(o => <option key={o.id} value={o.id}>{o.label}</option>)}
            </select>
          </div>
          <div className="flex flex-col gap-1">
            <label className="text-[10px] font-semibold text-gray-600 uppercase tracking-widest">Parcial</label>
            <select value={parcial} onChange={e => setParcial(e.target.value ? Number(e.target.value) : "")} className={selectCls}>
              <option value="">Todos</option>
              {[1,2,3].map(p => <option key={p} value={p}>Parcial {p}</option>)}
            </select>
          </div>
          <Btn onClick={buscar} disabled={buscando}>
            {buscando ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Search size={14} aria-hidden="true" />}
            Buscar
          </Btn>
        </div>
      </div>

      {!buscando && buscado && filas.length === 0 && (
        <EmptyState icon={Search} title="No existen calificaciones para los filtros seleccionados." />
      )}
      {!buscado && (
        <EmptyState icon={Search} title="Defina al menos un filtro y presione Buscar." />
      )}

      {filas.length > 0 && (
        <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <caption className="sr-only">Resultados de búsqueda avanzada de calificaciones</caption>
            <thead>
              <tr className="bg-[#F5F7FA] border-b border-gray-200">
                <th scope="col" aria-sort={orden.campo === "estudiante" ? (orden.asc ? "ascending" : "descending") : "none"}
                  className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide whitespace-nowrap">
                  <button type="button" onClick={() => ordenarPor("estudiante")}
                    className="inline-flex items-center gap-1 font-semibold uppercase tracking-wide focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40 rounded">
                    Estudiante {orden.campo === "estudiante" && (orden.asc ? "▲" : "▼")}
                  </button>
                </th>
                <th scope="col" className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide whitespace-nowrap">Curso</th>
                <th scope="col" className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide whitespace-nowrap">Materia</th>
                <th scope="col" className="text-center px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide whitespace-nowrap">Parcial</th>
                <th scope="col" aria-sort={orden.campo === "promedio" ? (orden.asc ? "ascending" : "descending") : "none"}
                  className="text-center px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide whitespace-nowrap">
                  <button type="button" onClick={() => ordenarPor("promedio")}
                    className="inline-flex items-center gap-1 font-semibold uppercase tracking-wide focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40 rounded">
                    Promedio {orden.campo === "promedio" && (orden.asc ? "▲" : "▼")}
                  </button>
                </th>
                <th scope="col" className="text-center px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide whitespace-nowrap">Papeleta</th>
              </tr>
            </thead>
            <tbody>
              {filasPagina.map((r, idx) => (
                <tr key={r.idCalificacion} className={`border-b border-gray-100 ${idx % 2 === 0 ? "bg-white" : "bg-[#FAFBFC]"}`}>
                  <td className="px-4 py-3 font-medium text-[#1A1A1A] whitespace-nowrap">{r.estudiante}</td>
                  <td className="px-4 py-3 text-gray-600 whitespace-nowrap">{r.curso}</td>
                  <td className="px-4 py-3 text-gray-600 whitespace-nowrap">{r.materia}</td>
                  <td className="px-4 py-3 text-center">{r.parcial}</td>
                  <td className="px-4 py-3 text-center">
                    <span className={`inline-flex items-center justify-center w-14 h-7 rounded-lg text-sm font-bold
                      ${r.enRiesgo ? "bg-red-100 text-[#C62828]" : "bg-[#EAF2FB] text-[#1F4E79]"}`}>{r.promedio}</span>
                  </td>
                  <td className="px-4 py-3 text-center whitespace-nowrap">
                    <div className="flex items-center justify-center">
                      <button type="button" onClick={() => generarPapeleta(r)} disabled={generandoPapeletaId === r.idCalificacion}
                        aria-label={`Generar papeleta de ${r.estudiante}`}
                        className="inline-flex items-center gap-1 text-xs font-medium text-[#2E75B6] hover:underline focus:outline-none disabled:opacity-50">
                        {generandoPapeletaId === r.idCalificacion
                          ? <Loader2 size={12} className="animate-spin" aria-hidden="true" />
                          : <FileDown size={12} aria-hidden="true" />}
                        Generar Papeleta
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          </div>
          {totalPaginas > 1 && (
            <div className="px-4 py-3 bg-[#F5F7FA] border-t border-gray-200 flex items-center justify-end gap-2 text-xs text-gray-600">
              <button type="button" aria-label="Página anterior" disabled={pagina <= 1} onClick={() => setPagina(p => p - 1)}
                className="px-2 py-1 rounded border border-gray-300 disabled:opacity-40 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40"><span aria-hidden="true">‹</span></button>
              <span aria-live="polite">Página {pagina} de {totalPaginas}</span>
              <button type="button" aria-label="Página siguiente" disabled={pagina >= totalPaginas} onClick={() => setPagina(p => p + 1)}
                className="px-2 py-1 rounded border border-gray-300 disabled:opacity-40 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40"><span aria-hidden="true">›</span></button>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
