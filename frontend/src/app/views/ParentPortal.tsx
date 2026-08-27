import { useEffect, useState } from "react";
import {
  AlertCircle, AlertTriangle, BookOpen, CheckCircle2, Clock, DollarSign, FileUp as FileUpIcon,
  CalendarDays, ChevronDown, ChevronLeft, ChevronRight, Folder, GraduationCap, Home, Loader2, LogOut, Menu, Search, Send, Smartphone, Upload, Users, X,
} from "lucide-react";
import { ApiError } from "../../api/client";
import type { RolSistema } from "../../api/auth";
import {
  estudiantes as estudiantesApi, asistencia as asistenciaApi,
  finanzas as finanzasApi, mensajes as mensajesApi, notificaciones as notificacionesApi,
  tareas as tareasApi,
  type EstudianteConParalelo, type AsistenciaRegistro,
  type ObligacionResponse, type MensajeResponse, type NotificacionResponse, type EntregaResponse,
  type RubroResponse, type TipoNotificacion,
} from "../../api/sagab";
import { EmptyState } from "../components/EmptyState";
import { Badge } from "../components/Badge";
import { Btn } from "../components/Btn";
import { DateField } from "../components/DateField";
import { FileUpload } from "../components/FileUpload";
import { Modal } from "../components/Modal";
import { useToast } from "../components/Toast";
import { initials } from "../helpers";
import { PAYMENT_CFG, ESTADO_TO_STATUS } from "../paymentConfig";
import { MisMateriasView } from "./MisMateriasView";
import { CalendarView } from "./CalendarView";
// Formulario de pago por transferencia en Bootstrap (a pedido explícito), escopado bajo
// ".matricula-form" — mismo mecanismo que ya usa MatriculaView, ver scripts/scope-bootstrap.mjs.
import "../../styles/forms-scoped.css";

type ParentTab = "home" | "grades" | "attendance" | "tareas" | "materias" | "calendar" | "payments";
type FiltroDeberes = "TODOS" | EntregaResponse["estado"];

const ESTADO_ENTREGA_BADGE: Record<EntregaResponse["estado"], { v: "success" | "warning" | "error" | "info"; label: string }> = {
  PENDIENTE: { v: "info", label: "Pendiente" },
  ENTREGADO: { v: "warning", label: "Entregado" },
  REVISADO:  { v: "success", label: "Revisado" },
};

const TEMAS_MATERIA = [
  { barra: "from-blue-600 to-cyan-500", suave: "bg-blue-50", texto: "text-blue-800", borde: "border-blue-200" },
  { barra: "from-violet-600 to-fuchsia-500", suave: "bg-violet-50", texto: "text-violet-800", borde: "border-violet-200" },
  { barra: "from-emerald-600 to-teal-500", suave: "bg-emerald-50", texto: "text-emerald-800", borde: "border-emerald-200" },
  { barra: "from-amber-500 to-orange-500", suave: "bg-amber-50", texto: "text-amber-900", borde: "border-amber-200" },
  { barra: "from-rose-600 to-pink-500", suave: "bg-rose-50", texto: "text-rose-800", borde: "border-rose-200" },
] as const;

type TemaMateria = (typeof TEMAS_MATERIA)[number];

function temaMateria(nombre: string): TemaMateria {
  const indice = Array.from(nombre).reduce((total, caracter) => total + caracter.charCodeAt(0), 0) % TEMAS_MATERIA.length;
  return TEMAS_MATERIA[indice];
}

// Título de la notificación cuando no es de tipo CALIFICACION (esas usan n.materia directamente).
const TITULO_NOTIFICACION: Record<TipoNotificacion, string> = {
  CALIFICACION: "Calificación",
  PAGO: "Pago pendiente",
  MENSAJE: "Mensaje",
  SISTEMA: "Aviso",
  CALENDARIO: "Nueva actividad en el calendario",
};

export function ParentPortal({ onLogout, embed = false, nombre = "", rol = "REPRESENTANTE" }: {
  onLogout: () => void; embed?: boolean; nombre?: string; rol?: RolSistema;
}) {
  const toast = useToast();
  const esRepresentante = rol === "REPRESENTANTE";
  const esEstudiante = rol === "ESTUDIANTE";
  const [tab, setTab] = useState<ParentTab>("home");
  const [menuEstudianteAbierto, setMenuEstudianteAbierto] = useState(false);
  const [hijos, setHijos] = useState<EstudianteConParalelo[]>([]);
  const [idEstudiante, setIdEstudiante] = useState<number | null>(null);
  const [asistenciaHist, setAsistenciaHist] = useState<AsistenciaRegistro[]>([]);
  const [obligaciones, setObligaciones] = useState<ObligacionResponse[]>([]);
  const [entregas, setEntregas] = useState<EntregaResponse[]>([]);
  const [inbox, setInbox] = useState<MensajeResponse[]>([]);
  const [mensajeAbierto, setMensajeAbierto] = useState<MensajeResponse | null>(null);
  const [notifs, setNotifs] = useState<NotificacionResponse[]>([]);
  const [loading, setLoading] = useState(!embed);
  const [errorApi, setErrorApi] = useState<string | null>(null);
  const [erroresInicio, setErroresInicio] = useState<string[]>([]);
  const [erroresEstudiante, setErroresEstudiante] = useState<string[]>([]);
  const [parcialNotas, setParcialNotas] = useState<1 | 2 | 3>(1);
  const [materiaNotasAbierta, setMateriaNotasAbierta] = useState<string | null>(null);
  const [parcialDeberes, setParcialDeberes] = useState<1 | 2 | 3>(1);
  const [filtroDeberes, setFiltroDeberes] = useState<FiltroDeberes>("TODOS");
  const [busquedaDeberes, setBusquedaDeberes] = useState("");
  const [materiaDeberesAbierta, setMateriaDeberesAbierta] = useState<string | null>(null);
  const [entregaDeberesAbierta, setEntregaDeberesAbierta] = useState<number | null>(null);

  const tabs: { id: ParentTab; label: string; icon: React.ElementType }[] = [
    { id:"home",       label:"Inicio",     icon: Home },
    { id:"materias",   label:"Mis materias", icon: GraduationCap },
    { id:"tareas",     label:"Deberes",    icon: FileUpIcon },
    { id:"grades",     label:"Notas",      icon: BookOpen },
    { id:"attendance", label:"Asistencia", icon: Users },
    { id:"calendar",   label:"Calendario",  icon: CalendarDays },
    { id:"payments",   label:"Pagos",      icon: DollarSign },
  ];

  const seleccionarTab = (id: ParentTab) => {
    setTab(id);
    setMenuEstudianteAbierto(false);
  };

  useEffect(() => {
    if (!menuEstudianteAbierto) return;
    const cerrarConEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setMenuEstudianteAbierto(false);
    };
    document.addEventListener("keydown", cerrarConEscape);
    const overflowAnterior = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", cerrarConEscape);
      document.body.style.overflow = overflowAnterior;
    };
  }, [menuEstudianteAbierto]);

  useEffect(() => {
    if (embed) { setLoading(false); return; }
    let vigente = true;
    setLoading(true);
    setErrorApi(null);
    setErroresInicio([]);
    void Promise.allSettled([
      estudiantesApi.mios(),
      mensajesApi.mias(),
      notificacionesApi.mias(),
    ]).then(([hijosResult, mensajesResult, notificacionesResult]) => {
      if (!vigente) return;
      if (hijosResult.status === "fulfilled") {
        setHijos(hijosResult.value);
        setIdEstudiante(hijosResult.value[0]?.id ?? null);
      } else {
        setErrorApi(hijosResult.reason instanceof ApiError ? hijosResult.reason.message : "No se pudo cargar la información de estudiantes.");
      }
      if (mensajesResult.status === "fulfilled") setInbox(mensajesResult.value);
      if (notificacionesResult.status === "fulfilled") setNotifs(notificacionesResult.value);
      setErroresInicio([
        mensajesResult.status === "rejected" ? "No se pudieron cargar los mensajes institucionales." : null,
        notificacionesResult.status === "rejected" ? "No se pudieron cargar las notificaciones." : null,
      ].filter((mensaje): mensaje is string => mensaje != null));
    }).finally(() => { if (vigente) setLoading(false); });
    return () => { vigente = false; };
  }, [embed]);

  const marcarNotificacionLeida = async (id: number) => {
    setNotifs(prev => prev.filter(n => n.idNotificacion !== id));
    try {
      await notificacionesApi.marcarLeida(id);
    } catch {
      try {
        setNotifs(await notificacionesApi.mias());
      } catch {
        toast.error("No se pudo confirmar ni restaurar el estado de la notificación.");
      }
    }
  };

  const abrirNotificacion = async (notificacion: NotificacionResponse) => {
    if (!notificacion.leida) await marcarNotificacionLeida(notificacion.idNotificacion);
    if (notificacion.tipo === "CALENDARIO") setTab("calendar");
  };

  const abrirMensaje = async (mensaje: MensajeResponse) => {
    setMensajeAbierto(mensaje);
    if (mensaje.leido) return;
    setInbox(prev => prev.map(m => m.idMensaje === mensaje.idMensaje ? { ...m, leido: true } : m));
    try {
      await mensajesApi.marcarLeido(mensaje.idMensaje);
      window.dispatchEvent(new CustomEvent("sagab:mensajes-actualizados"));
    } catch {
      try {
        setInbox(await mensajesApi.mias());
      } catch {
        toast.error("No se pudo confirmar ni restaurar el estado del mensaje.");
      }
    }
  };

  useEffect(() => {
    if (embed || idEstudiante == null) return;
    let vigente = true;
    setAsistenciaHist([]);
    setObligaciones([]);
    setEntregas([]);
    setErroresEstudiante([]);
    void Promise.allSettled([
      asistenciaApi.porEstudiante(idEstudiante),
      finanzasApi.porEstudiante(idEstudiante),
      tareasApi.misEntregas(idEstudiante),
    ]).then(([asistenciaResult, obligacionesResult, entregasResult]) => {
      if (!vigente) return;
      if (asistenciaResult.status === "fulfilled") setAsistenciaHist(asistenciaResult.value);
      if (obligacionesResult.status === "fulfilled") setObligaciones(obligacionesResult.value);
      if (entregasResult.status === "fulfilled") setEntregas(entregasResult.value);
      setErroresEstudiante([
        asistenciaResult.status === "rejected" ? "No se pudo cargar la asistencia." : null,
        obligacionesResult.status === "rejected" ? "No se pudieron cargar los pagos." : null,
        entregasResult.status === "rejected" ? "No se pudieron cargar los deberes." : null,
      ].filter((mensaje): mensaje is string => mensaje != null));
    });
    return () => { vigente = false; };
  }, [embed, idEstudiante]);

  useEffect(() => {
    setParcialNotas(1);
    setParcialDeberes(1);
    setFiltroDeberes("TODOS");
    setBusquedaDeberes("");
  }, [idEstudiante]);

  useEffect(() => {
    setMateriaDeberesAbierta(null);
    setEntregaDeberesAbierta(null);
  }, [parcialDeberes, filtroDeberes, busquedaDeberes]);

  useEffect(() => { setMateriaNotasAbierta(null); }, [parcialNotas, idEstudiante]);

  const recargarEntregas = async (): Promise<boolean> => {
    if (idEstudiante == null) return false;
    try {
      setEntregas(await tareasApi.misEntregas(idEstudiante));
      return true;
    } catch {
      return false;
    }
  };
  const recargarObligaciones = async (): Promise<boolean> => {
    if (idEstudiante == null) return false;
    try {
      setObligaciones(await finanzasApi.porEstudiante(idEstudiante));
      return true;
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : "No se pudo actualizar el estado de los pagos.");
      return false;
    }
  };

  // Fuente única: las notas numéricas de deberes que el docente ya revisó. Así Inicio y
  // Notas reflejan exactamente la misma información sin depender de una carga manual paralela.
  const entregasCalificadas = entregas.filter(e => e.estado === "REVISADO" && e.nota != null);
  const promediosPorAsignatura = Array.from(
    entregasCalificadas.reduce((grupos, entrega) => {
      const notasMateria = grupos.get(entrega.materia) ?? [];
      notasMateria.push(entrega.nota!);
      grupos.set(entrega.materia, notasMateria);
      return grupos;
    }, new Map<string, number[]>()),
    ([materia, notasMateria]) => ({
      materia,
      promedio: notasMateria.reduce((total, nota) => total + nota, 0) / notasMateria.length,
      actividades: notasMateria.length,
    }),
  ).sort((a, b) => a.materia.localeCompare(b.materia, "es"));
  const promedioGeneral = promediosPorAsignatura.length > 0
    ? promediosPorAsignatura.reduce((total, item) => total + item.promedio, 0) / promediosPorAsignatura.length
    : null;

  const presentes = asistenciaHist.filter(a => a.estado === "PRESENTE").length;
  const justificadas = asistenciaHist.filter(a => a.estado === "AUSENCIA_JUSTIFICADA").length;
  const injustificadas = asistenciaHist.filter(a => a.estado === "AUSENCIA_INJUSTIFICADA").length;
  const totalAsistencia = asistenciaHist.length;
  const pctAsistencia = totalAsistencia > 0 ? Math.round((presentes / totalAsistencia) * 100) : null;

  const saldoPendiente = obligaciones
    .filter(o => o.estado === "PENDIENTE" || o.estado === "VENCIDO")
    .reduce((s, o) => s + o.valor, 0);
  const vencidas = obligaciones.filter(o => o.estado === "VENCIDO");

  const hijoActivo = hijos.find(h => h.id === idEstudiante) ?? null;
  const deberesCalificadosParcial = entregas.filter(e =>
    e.parcial === parcialNotas && e.estado === "REVISADO" && e.nota != null);
  const notasPorMateria = Array.from(
    deberesCalificadosParcial.reduce((grupos, entrega) => {
      const actuales = grupos.get(entrega.materia) ?? [];
      actuales.push(entrega);
      grupos.set(entrega.materia, actuales);
      return grupos;
    }, new Map<string, EntregaResponse[]>()),
  ).sort(([materiaA], [materiaB]) => materiaA.localeCompare(materiaB, "es"));
  const prioridadEstado: Record<EntregaResponse["estado"], number> = { PENDIENTE: 0, ENTREGADO: 1, REVISADO: 2 };
  const deberesDelParcial = entregas.filter(e => e.parcial === parcialDeberes).sort((a, b) =>
    prioridadEstado[a.estado] - prioridadEstado[b.estado]
      || new Date(a.fechaLimite).getTime() - new Date(b.fechaLimite).getTime());
  const terminoDeberes = busquedaDeberes.trim().toLocaleLowerCase("es");
  const deberesFiltrados = deberesDelParcial.filter(entrega =>
    (filtroDeberes === "TODOS" || entrega.estado === filtroDeberes)
      && (!terminoDeberes || `${entrega.tituloTarea} ${entrega.materia} ${entrega.curso}`.toLocaleLowerCase("es").includes(terminoDeberes)));
  const deberesPorMateria = Array.from(
    deberesFiltrados.reduce((grupos, entrega) => {
      const actuales = grupos.get(entrega.materia) ?? [];
      actuales.push(entrega);
      grupos.set(entrega.materia, actuales);
      return grupos;
    }, new Map<string, EntregaResponse[]>()),
  ).sort(([materiaA], [materiaB]) => materiaA.localeCompare(materiaB, "es"));

  return (
    <div className={embed ? "p-4 sm:p-6" : "min-h-screen bg-white/45 p-3 sm:p-6"} style={{ fontFamily:"'Inter', sans-serif" }}>
      <div className="max-w-6xl mx-auto">
        {/* Header */}
        <div className="rounded-2xl bg-[#1F4E79] px-4 pb-4 pt-4 shadow-lg shadow-blue-950/10 sm:px-7 sm:pb-6 sm:pt-6">
          <div className="flex items-center justify-between gap-3">
            <div className="flex min-w-0 items-center gap-3">
              {!embed && esEstudiante && hijoActivo && (
                <button type="button" onClick={() => setMenuEstudianteAbierto(true)} aria-label="Abrir menú del estudiante" aria-expanded={menuEstudianteAbierto}
                  className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl border border-white/20 bg-white/10 text-white transition hover:bg-white/20 focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60 md:hidden">
                  <Menu size={20} aria-hidden="true" />
                </button>
              )}
              <div className="min-w-0">
              <p className="text-white/60 text-xs">Buenos días,</p>
              <h1 className="mt-0.5 truncate text-lg font-bold text-white sm:text-2xl">{nombre || (esRepresentante ? "Representante" : "Estudiante")}</h1>
              </div>
            </div>
            <button type="button" onClick={onLogout} aria-label="Cerrar sesión"
              className={`${esEstudiante ? "hidden md:flex" : "flex"} w-9 h-9 bg-white/10 rounded-full items-center justify-center hover:bg-white/20 focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60 transition-colors flex-shrink-0`}>
              <LogOut size={16} className="text-white" aria-hidden="true" />
            </button>
          </div>
          {hijos.length > 1 && (
            <label>
              <span className="sr-only">Seleccionar estudiante</span>
              <select value={idEstudiante ?? ""} onChange={e => setIdEstudiante(Number(e.target.value))}
                className="mt-3 w-full sm:w-72 bg-white/10 text-white text-xs rounded-lg px-2.5 py-1.5 outline-none">
                {hijos.map(h => <option key={h.id} value={h.id} className="text-[#1A1A1A]">{h.nombreCompleto}</option>)}
              </select>
            </label>
          )}

          {/* Tabs */}
          {!embed && hijoActivo && (
            <div className={`${esEstudiante ? "hidden md:flex" : "flex"} gap-2 mt-5 overflow-x-auto`} role="tablist" aria-label="Secciones del portal familiar">
              {tabs.map(({ id, label, icon: Icon }) => (
                <button key={id} type="button" role="tab" aria-selected={tab === id} onClick={() => seleccionarTab(id)}
                  className={`flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-sm font-medium whitespace-nowrap transition-colors flex-shrink-0
                    focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60
                    ${tab === id ? "bg-white text-[#1F4E79]" : "text-white/70 hover:bg-white/10"}`}>
                  <Icon size={15} aria-hidden="true" />{label}
                </button>
              ))}
            </div>
          )}
        </div>

        {!embed && esEstudiante && hijoActivo && (
          <div className={`fixed inset-0 z-[80] md:hidden ${menuEstudianteAbierto ? "pointer-events-auto" : "pointer-events-none"}`} aria-hidden={!menuEstudianteAbierto}>
            <button type="button" aria-label="Cerrar menú" onClick={() => setMenuEstudianteAbierto(false)} tabIndex={menuEstudianteAbierto ? 0 : -1}
              className={`absolute inset-0 bg-slate-950/45 backdrop-blur-[2px] transition-opacity duration-200 ${menuEstudianteAbierto ? "opacity-100" : "opacity-0"}`} />
            <aside aria-label="Menú del estudiante"
              className={`absolute inset-y-0 left-0 flex w-[82vw] max-w-[300px] flex-col overflow-hidden bg-white shadow-2xl transition-transform duration-300 ease-out ${menuEstudianteAbierto ? "translate-x-0" : "-translate-x-full"}`}>
              <div className="bg-gradient-to-br from-[#1F4E79] to-[#2E75B6] px-4 pb-5 pt-4 text-white">
                <div className="flex items-center justify-between gap-3">
                  <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-white/15"><GraduationCap size={21} aria-hidden="true" /></span>
                  <button type="button" onClick={() => setMenuEstudianteAbierto(false)} aria-label="Cerrar menú"
                    className="flex h-9 w-9 items-center justify-center rounded-xl bg-white/10 transition hover:bg-white/20 focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60">
                    <X size={19} aria-hidden="true" />
                  </button>
                </div>
                <p className="mt-4 text-[10px] font-semibold uppercase tracking-[0.18em] text-white/60">Portal estudiantil</p>
                <p className="mt-1 truncate text-base font-bold">{nombre || hijoActivo.nombreCompleto}</p>
                {hijoActivo.paralelo && <p className="mt-0.5 text-xs text-white/70">{hijoActivo.paralelo}</p>}
              </div>

              <nav className="min-h-0 flex-1 overflow-y-auto px-3 py-4" aria-label="Opciones del estudiante">
                <p className="mb-2 px-2 text-[10px] font-bold uppercase tracking-[0.16em] text-gray-400">Secciones</p>
                <div className="space-y-1">
                  {tabs.map(({ id, label, icon: Icon }) => (
                    <button key={id} type="button" onClick={() => seleccionarTab(id)} aria-current={tab === id ? "page" : undefined}
                      className={`flex w-full items-center gap-3 rounded-xl px-3 py-3 text-left text-sm font-semibold transition focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40 ${tab === id ? "bg-[#EAF2FB] text-[#1F4E79] shadow-sm" : "text-gray-600 hover:bg-gray-100 hover:text-gray-900"}`}>
                      <span className={`flex h-9 w-9 flex-shrink-0 items-center justify-center rounded-lg ${tab === id ? "bg-white text-[#2E75B6]" : "bg-gray-100 text-gray-500"}`}>
                        <Icon size={18} aria-hidden="true" />
                      </span>
                      <span className="flex-1">{label}</span>
                      {tab === id && <span className="h-2 w-2 rounded-full bg-[#2E75B6]" aria-hidden="true" />}
                    </button>
                  ))}
                </div>
              </nav>

              <div className="border-t border-gray-200 p-3">
                <button type="button" onClick={onLogout} className="flex w-full items-center gap-3 rounded-xl px-3 py-3 text-left text-sm font-semibold text-red-700 transition hover:bg-red-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-red-300">
                  <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-red-50"><LogOut size={18} aria-hidden="true" /></span>
                  Cerrar sesión
                </button>
              </div>
            </aside>
          </div>
        )}

        {/* Content */}
        <div className="mt-5 space-y-5">
          {embed && (
            <EmptyState icon={Smartphone} title="Vista previa del Portal Familiar"
              description="Inicie sesión con una cuenta de representante para ver los datos reales de un estudiante." />
          )}

          {!embed && loading && (
            <div className="text-center text-sm text-gray-600 py-8"><Loader2 size={16} className="animate-spin inline-block mr-2" aria-hidden="true" />Cargando…</div>
          )}

          {!embed && !loading && (errorApi || erroresInicio.length > 0 || erroresEstudiante.length > 0) && (
            <div role="alert" className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
              <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />
              <span>{[errorApi, ...erroresInicio, ...erroresEstudiante].filter(Boolean).join(" ")}</span>
            </div>
          )}

          {!embed && !loading && !errorApi && hijos.length === 0 && (
            <EmptyState icon={Users}
              title={esRepresentante ? "Aún no tiene estudiantes registrados a su cargo." : "No se encontró su información de estudiante. Contacte a la administración."} />
          )}

          {!embed && !loading && hijoActivo && tab === "home" && (
            <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
              {/* Columna principal */}
              <div className="lg:col-span-2 space-y-5">
                <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5">
                  <div className="flex items-center gap-3 mb-4">
                    <div aria-hidden="true" className="w-11 h-11 bg-[#EAF2FB] rounded-full flex items-center justify-center text-sm font-bold text-[#1F4E79] flex-shrink-0">
                      {initials(hijoActivo.nombreCompleto)}
                    </div>
                    <div>
                      <p className="font-semibold text-[#1A1A1A] text-sm">{hijoActivo.nombreCompleto}</p>
                      {hijoActivo.paralelo && <p className="text-xs text-gray-600">{hijoActivo.paralelo}</p>}
                    </div>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                    <div className={`rounded-xl p-4 border text-center ${promedioGeneral != null && promedioGeneral < 7 ? "bg-red-50 border-red-100" : "bg-gray-50 border-gray-100"}`}>
                      <p className="text-[10px] text-gray-600 mb-1">Promedio general</p>
                      <p className={`text-2xl font-bold ${promedioGeneral != null && promedioGeneral < 7 ? "text-[#C62828]" : "text-[#1A1A1A]"}`}>
                        {promedioGeneral != null ? promedioGeneral.toFixed(1) : "--"}
                      </p>
                      {promedioGeneral != null && promedioGeneral < 7 && <p className="text-[10px] text-[#C62828] font-medium mt-0.5">En riesgo</p>}
                      {promedioGeneral != null && promedioGeneral >= 7 && <p className="mt-0.5 text-[10px] text-gray-500">Deberes calificados</p>}
                    </div>
                    <div className="bg-[#EAF2FB] rounded-xl p-4 border border-blue-100 text-center">
                      <p className="text-[10px] text-gray-600 mb-1">Asistencia</p>
                      <p className="text-2xl font-bold text-[#1F4E79]">{pctAsistencia != null ? `${pctAsistencia}%` : "--"}</p>
                      <p className="text-[10px] text-gray-600 mt-0.5">Últimos 6 meses</p>
                    </div>
                    <div className={`rounded-xl p-4 border text-center ${saldoPendiente > 0 ? "bg-amber-50 border-amber-100" : "bg-gray-50 border-gray-100"}`}>
                      <p className="text-[10px] text-gray-600 mb-1">Saldo</p>
                      <p className={`text-2xl font-bold ${saldoPendiente > 0 ? "text-amber-600" : "text-[#1A1A1A]"}`}>${saldoPendiente.toFixed(0)}</p>
                      <p className={`text-[10px] font-medium mt-0.5 ${saldoPendiente > 0 ? "text-amber-600" : "text-gray-600"}`}>
                        {saldoPendiente > 0 ? "Pendiente" : "Al día"}
                      </p>
                    </div>
                  </div>
                </div>

                {promedioGeneral != null && promedioGeneral < 7 && (
                  <div className="bg-red-50 rounded-2xl border border-red-200 p-4 flex gap-3">
                    <AlertTriangle size={17} className="text-[#C62828] flex-shrink-0 mt-0.5" aria-hidden="true" />
                    <div>
                      <p className="text-sm font-semibold text-[#C62828]">Riesgo académico detectado</p>
                      <p className="text-xs text-red-700 mt-0.5 leading-relaxed">Promedio general {promedioGeneral.toFixed(1)}/10. Se recomienda refuerzo académico.</p>
                    </div>
                  </div>
                )}
              </div>

              {/* Columna lateral */}
              <div className="lg:col-span-1 space-y-5">
                <details className="group overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-sm">
                  <summary className="flex cursor-pointer list-none items-center justify-between gap-3 p-4 transition hover:bg-[#F8FAFC] focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2E75B6]/40 [&::-webkit-details-marker]:hidden sm:p-5">
                    <span className="flex min-w-0 items-center gap-3">
                      <span className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl bg-[#EAF2FB] text-[#2E75B6]"><Folder size={19} aria-hidden="true" /></span>
                      <span className="min-w-0"><span className="block text-sm font-bold text-[#1A1A1A]">Notificaciones académicas</span><span className="block text-[11px] text-gray-500">Toque para ver el historial</span></span>
                    </span>
                    <span className="flex flex-shrink-0 items-center gap-2">
                      {notifs.some(n => !n.leida) ? (
                        <span className="rounded-full bg-[#C62828] px-2.5 py-1 text-[10px] font-bold text-white">{notifs.filter(n => !n.leida).length} nueva{notifs.filter(n => !n.leida).length === 1 ? "" : "s"}</span>
                      ) : <span className="rounded-full bg-gray-100 px-2.5 py-1 text-[10px] font-semibold text-gray-600">{notifs.length}</span>}
                      <ChevronDown size={18} className="text-gray-400 transition-transform group-open:rotate-180" aria-hidden="true" />
                    </span>
                  </summary>
                  <div className="border-t border-gray-100 bg-[#F8FAFC] p-3 sm:p-4">
                    {notifs.length === 0 ? (
                      <div className="rounded-xl border border-dashed border-gray-200 bg-white px-3 py-5 text-center text-xs text-gray-600">No hay notificaciones por el momento.</div>
                    ) : (
                    <ul className="max-h-80 space-y-2 overflow-y-auto pr-1">
                      {notifs.map(n => {
                        // materia/calificacion solo existen para tipo CALIFICACION; el resto
                        // (PAGO, MENSAJE, SISTEMA) solo trae texto libre en n.mensaje.
                        const titulo = n.tipo === "CALIFICACION" ? n.materia : TITULO_NOTIFICACION[n.tipo];
                        return (
                        <li key={n.idNotificacion}>
                          <button type="button" onClick={() => void abrirNotificacion(n)}
                            aria-label={n.leida ? undefined : `Marcar como leída: ${titulo}`}
                            className={`w-full text-left rounded-xl border p-3 transition-colors
                              ${n.tipo === "CALENDARIO" ? "border-blue-200 bg-gradient-to-r from-blue-50 to-cyan-50 hover:from-blue-100 hover:to-cyan-100 cursor-pointer" : n.leida ? "border-gray-100 bg-white" : "border-red-200 bg-red-50 hover:bg-red-100/70 cursor-pointer"}`}>
                            <div className="flex items-start gap-2.5">
                              {n.tipo === "CALENDARIO" ? <span className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-lg bg-[#2E75B6] text-white"><CalendarDays size={16} /></span> : <span aria-hidden="true" className={`w-2 h-2 rounded-full mt-1.5 flex-shrink-0 ${!n.leida ? "bg-[#C62828]" : "bg-transparent"}`} />}
                              <div className="flex-1 min-w-0">
                                <div className="flex items-center justify-between gap-2">
                                  <p className={`text-xs font-semibold ${!n.leida ? "text-[#1A1A1A]" : "text-gray-500"}`}>
                                    {!n.leida && <span className="sr-only">No leída: </span>}{titulo}
                                  </p>
                                  {n.tipo === "CALIFICACION" && n.calificacion != null && (
                                    <span className={`text-xs font-bold font-mono flex-shrink-0 ${!n.leida ? "text-[#C62828]" : "text-gray-500"}`}>{n.calificacion}</span>
                                  )}
                                </div>
                                <p className="text-[11px] text-gray-600 mt-1 leading-relaxed">{n.mensaje}</p>
                                {n.tipo === "CALENDARIO" && <p className="mt-1.5 text-[11px] font-bold text-[#2E75B6]">Toca para revisar el calendario →</p>}
                                <p className="text-[10px] text-gray-500 mt-1.5">
                                  {new Date(n.creadoEn).toLocaleString("es-EC", { day:"2-digit", month:"short", year:"numeric", hour:"2-digit", minute:"2-digit" })}
                                </p>
                              </div>
                            </div>
                          </button>
                        </li>
                        );
                      })}
                    </ul>
                    )}
                  </div>
                </details>

                <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5">
                  <div className="mb-3 flex items-center justify-between gap-2"><p className="text-sm font-semibold text-[#1A1A1A]">Mensajes institucionales</p>{inbox.some(m => !m.leido) && <span className="rounded-full bg-[#C62828] px-2 py-0.5 text-[10px] font-bold text-white">{inbox.filter(m => !m.leido).length} sin leer</span>}</div>
                  {mensajeAbierto ? (
                    <div>
                      <button type="button" onClick={() => setMensajeAbierto(null)} className="mb-2 text-[11px] font-medium text-[#2E75B6] hover:underline">← Volver al historial</button>
                      <p className="text-sm font-semibold text-[#1A1A1A]">{mensajeAbierto.asunto}</p>
                      <p className="mt-0.5 text-[11px] text-gray-500">De: {mensajeAbierto.remitente}</p>
                      <p className="mt-3 whitespace-pre-wrap text-xs leading-relaxed text-gray-700">{mensajeAbierto.cuerpo}</p>
                    </div>
                  ) : inbox.length === 0 ? (
                    <p className="text-xs text-gray-600">Aún no tiene mensajes.</p>
                  ) : (
                    <ul className="space-y-3">
                      {inbox.slice(0, 5).map(m => (
                        <li key={m.idMensaje}>
                          <button type="button" onClick={() => void abrirMensaje(m)} className="flex w-full items-start gap-2.5 rounded-lg p-1.5 text-left hover:bg-[#EAF2FB]">
                          <span aria-hidden="true" className={`w-2 h-2 rounded-full mt-1.5 flex-shrink-0 ${!m.leido ? "bg-[#2E75B6]" : "bg-transparent"}`} />
                          <div className="flex-1 min-w-0">
                            <p className={`text-xs font-semibold ${!m.leido ? "text-[#1A1A1A]" : "text-gray-500"}`}>
                              {!m.leido && <span className="sr-only">No leído: </span>}{m.asunto}
                            </p>
                            <p className="text-[11px] text-gray-600 mt-0.5 truncate">{m.cuerpo}</p>
                          </div>
                          <span className="text-[10px] text-gray-600 whitespace-nowrap">
                            {new Date(m.enviadoEn).toLocaleDateString("es-EC", { day:"2-digit", month:"short" })}
                          </span>
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>
            </div>
          )}

          {!embed && !loading && hijoActivo && tab === "grades" && <>
            <div className="flex flex-col gap-3 rounded-2xl border border-blue-100 bg-gradient-to-r from-[#EAF2FB] to-white p-4 shadow-sm sm:flex-row sm:items-center sm:justify-between">
              <div>
                <p className="text-[10px] font-semibold uppercase tracking-widest text-[#2E75B6]">Notas de actividades</p>
                <h2 className="mt-0.5 text-lg font-bold text-[#1F4E79]">Parcial {parcialNotas}</h2>
                <p className="text-xs text-gray-600">Materias y deberes que ya fueron calificados por el docente.</p>
              </div>
              <div className="flex items-center justify-between gap-2 rounded-xl border border-blue-100 bg-white p-1.5 shadow-sm" aria-label="Cambiar de parcial">
                <button type="button" onClick={() => setParcialNotas(p => Math.max(1, p - 1) as 1 | 2 | 3)} disabled={parcialNotas === 1}
                  aria-label="Ir al parcial anterior"
                  className="flex h-9 w-9 items-center justify-center rounded-lg text-[#1F4E79] transition hover:bg-[#EAF2FB] disabled:cursor-not-allowed disabled:opacity-30 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40">
                  <ChevronLeft size={19} aria-hidden="true" />
                </button>
                <div className="flex items-center gap-1">
                  {([1, 2, 3] as const).map(p => <button key={p} type="button" onClick={() => setParcialNotas(p)}
                    aria-label={`Ver parcial ${p}`} aria-current={parcialNotas === p ? "page" : undefined}
                    className={`h-9 min-w-9 rounded-lg px-2 text-sm font-bold transition ${parcialNotas === p ? "bg-[#1F4E79] text-white shadow-sm" : "text-gray-500 hover:bg-gray-100"}`}>{p}</button>)}
                </div>
                <button type="button" onClick={() => setParcialNotas(p => Math.min(3, p + 1) as 1 | 2 | 3)} disabled={parcialNotas === 3}
                  aria-label="Ir al parcial siguiente"
                  className="flex h-9 w-9 items-center justify-center rounded-lg text-[#1F4E79] transition hover:bg-[#EAF2FB] disabled:cursor-not-allowed disabled:opacity-30 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40">
                  <ChevronRight size={19} aria-hidden="true" />
                </button>
              </div>
            </div>
            {notasPorMateria.length === 0 ? (
              <EmptyState icon={BookOpen} title={`Todavía no hay deberes calificados en el parcial ${parcialNotas}.`}
                description="Las notas aparecerán aquí automáticamente cuando el docente revise las entregas." />
            ) : (
              <div className="grid grid-cols-1 items-start gap-3 md:grid-cols-2 xl:grid-cols-3">
                {notasPorMateria.map(([materia, deberes], indice) => {
                  const promedio = deberes.reduce((total, deber) => total + (deber.nota ?? 0), 0) / deberes.length;
                  const enRiesgo = promedio < 7;
                  const abierta = materiaNotasAbierta === materia;
                  const colores = [
                    "from-blue-500 to-cyan-500", "from-violet-500 to-fuchsia-500",
                    "from-emerald-500 to-teal-500", "from-amber-500 to-orange-500",
                  ];
                  return <section key={materia} className={`self-start overflow-hidden rounded-xl border bg-white shadow-sm transition-shadow ${enRiesgo ? "border-red-200" : "border-gray-200"} ${abierta ? "shadow-md" : "hover:shadow-md"}`}>
                    <button type="button" onClick={() => setMateriaNotasAbierta(abierta ? null : materia)} aria-expanded={abierta}
                      className={`block w-full bg-gradient-to-r ${colores[indice % colores.length]} px-3 py-2.5 text-left text-white focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-white/70`}>
                      <div className="flex items-center justify-between gap-2.5">
                        <div className="min-w-0 flex-1"><p className="truncate text-sm font-bold">{materia}</p><p className="truncate text-[10px] text-white/80">{deberes[0].curso} · Parcial {parcialNotas} · {deberes.length} nota{deberes.length === 1 ? "" : "s"}</p></div>
                        <div className="flex-shrink-0 rounded-lg bg-white/20 px-2.5 py-1 text-center backdrop-blur-sm"><p className="text-[8px] font-semibold uppercase tracking-wide text-white/75">Promedio</p><p className="text-lg font-black leading-tight">{promedio.toFixed(2)}</p></div>
                        <ChevronDown size={17} className={`flex-shrink-0 text-white/80 transition-transform ${abierta ? "rotate-180" : ""}`} aria-hidden="true" />
                      </div>
                    </button>
                  </section>;
                })}
                {materiaNotasAbierta && notasPorMateria.filter(([materia]) => materia === materiaNotasAbierta).map(([materia, deberes]) => {
                  const promedio = deberes.reduce((total, deber) => total + (deber.nota ?? 0), 0) / deberes.length;
                  const indice = notasPorMateria.findIndex(([nombre]) => nombre === materia);
                  const colores = [
                    "from-blue-500 to-cyan-500", "from-violet-500 to-fuchsia-500",
                    "from-emerald-500 to-teal-500", "from-amber-500 to-orange-500",
                  ];
                  return <section key={`detalle-${materia}`} className="overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-md md:col-span-2 xl:col-span-3">
                    <div className={`flex items-center justify-between gap-3 bg-gradient-to-r ${colores[indice % colores.length]} px-4 py-3 text-white`}>
                      <div className="min-w-0"><p className="truncate text-sm font-bold">Notas de {materia}</p><p className="text-[10px] text-white/80">{deberes.length} actividad{deberes.length === 1 ? "" : "es"} · Promedio {promedio.toFixed(2)}</p></div>
                      <button type="button" onClick={() => setMateriaNotasAbierta(null)} aria-label="Cerrar notas de la materia" className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-lg bg-white/15 transition hover:bg-white/25 focus:outline-none focus-visible:ring-2 focus-visible:ring-white/70"><X size={16} aria-hidden="true" /></button>
                    </div>
                    <div className="grid max-h-80 grid-cols-1 items-start gap-px overflow-y-auto bg-gray-100 md:grid-cols-2 xl:grid-cols-3">
                      {deberes.map(deber => <div key={deber.idEntrega} className="flex min-w-0 items-center justify-between gap-2.5 bg-white px-3 py-2.5">
                        <div className="min-w-0"><p className="truncate text-xs font-semibold text-gray-900">{deber.tituloTarea}</p><p className="mt-0.5 truncate text-[9px] text-gray-500">Actividad calificada · {deber.puntaje} pts</p>{deber.observacionDocente && <p className="mt-0.5 line-clamp-1 text-[10px] italic text-gray-600">“{deber.observacionDocente}”</p>}</div>
                        <span className={`flex-shrink-0 rounded-lg px-2.5 py-1 text-sm font-black ${deber.nota! < 7 ? "bg-red-100 text-red-700" : "bg-green-100 text-green-800"}`}>{deber.nota!.toFixed(2)}<span className="text-[8px] font-semibold"> /10</span></span>
                      </div>)}
                    </div>
                  </section>;
                })}
              </div>
            )}
          </>}

          {!embed && !loading && hijoActivo && tab === "attendance" && <>
            {totalAsistencia === 0 ? (
              <EmptyState icon={Clock} title="Sin registros de asistencia." />
            ) : (
              <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5 max-w-xl">
                <p className="text-sm font-semibold text-[#1A1A1A] mb-4">Resumen · Últimos 6 meses</p>
                <div className="grid grid-cols-3 gap-3 mb-4 text-center">
                  <div><p className="text-2xl font-bold text-[#2E7D32]">{presentes}</p><p className="text-xs text-gray-600 mt-0.5">Presente</p></div>
                  <div><p className="text-2xl font-bold text-amber-500">{justificadas}</p><p className="text-xs text-gray-600 mt-0.5">A. justif.</p></div>
                  <div><p className="text-2xl font-bold text-[#C62828]">{injustificadas}</p><p className="text-xs text-gray-600 mt-0.5">A. injustif.</p></div>
                </div>
                <div className="h-2 rounded-full overflow-hidden flex bg-gray-100">
                  <div className="bg-[#2E7D32] h-full" style={{ width:`${(presentes/totalAsistencia)*100}%` }} />
                  <div className="bg-amber-400 h-full" style={{ width:`${(justificadas/totalAsistencia)*100}%` }} />
                  <div className="bg-[#C62828] h-full" style={{ width:`${(injustificadas/totalAsistencia)*100}%` }} />
                </div>
                <p className="text-xs text-center text-gray-600 mt-2">{pctAsistencia}% de asistencia</p>
              </div>
            )}
          </>}

          {!embed && !loading && hijoActivo && tab === "tareas" && <>
            <div className="flex flex-col gap-3 rounded-2xl border border-blue-100 bg-gradient-to-r from-[#EAF2FB] to-white p-4 shadow-sm sm:flex-row sm:items-center sm:justify-between">
              <div>
                <p className="text-[10px] font-semibold uppercase tracking-widest text-[#2E75B6]">Carpetas por materia</p>
                <h2 className="mt-0.5 text-lg font-bold text-[#1F4E79]">Deberes · Parcial {parcialDeberes}</h2>
                <p className="text-xs text-gray-600">Abra una materia para ver sus actividades. Primero aparecen las pendientes.</p>
              </div>
              <div className="flex items-center justify-between gap-2 rounded-xl border border-blue-100 bg-white p-1.5 shadow-sm" aria-label="Cambiar parcial de deberes">
                <button type="button" onClick={() => setParcialDeberes(p => Math.max(1, p - 1) as 1 | 2 | 3)} disabled={parcialDeberes === 1}
                  aria-label="Ir al parcial anterior"
                  className="flex h-9 w-9 items-center justify-center rounded-lg text-[#1F4E79] transition hover:bg-[#EAF2FB] disabled:cursor-not-allowed disabled:opacity-30 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40">
                  <ChevronLeft size={19} aria-hidden="true" />
                </button>
                <div className="flex items-center gap-1">
                  {([1, 2, 3] as const).map(p => <button key={p} type="button" onClick={() => setParcialDeberes(p)}
                    aria-label={`Ver deberes del parcial ${p}`} aria-current={parcialDeberes === p ? "page" : undefined}
                    className={`h-9 min-w-9 rounded-lg px-2 text-sm font-bold transition ${parcialDeberes === p ? "bg-[#1F4E79] text-white shadow-sm" : "text-gray-500 hover:bg-gray-100"}`}>{p}</button>)}
                </div>
                <button type="button" onClick={() => setParcialDeberes(p => Math.min(3, p + 1) as 1 | 2 | 3)} disabled={parcialDeberes === 3}
                  aria-label="Ir al parcial siguiente"
                  className="flex h-9 w-9 items-center justify-center rounded-lg text-[#1F4E79] transition hover:bg-[#EAF2FB] disabled:cursor-not-allowed disabled:opacity-30 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40">
                  <ChevronRight size={19} aria-hidden="true" />
                </button>
              </div>
            </div>

            <section className="rounded-2xl border border-gray-200 bg-white p-3 shadow-sm sm:p-4" aria-label="Organizar deberes">
              <label className="relative mb-3 block md:hidden">
                <span className="mb-1.5 block text-[10px] font-bold uppercase tracking-[0.14em] text-[#2E75B6]">Buscar en mis deberes</span>
                <Search size={17} className="pointer-events-none absolute bottom-3 left-3 text-[#2E75B6]" aria-hidden="true" />
                <input type="search" value={busquedaDeberes} onChange={e => setBusquedaDeberes(e.target.value)} placeholder="Materia, deber o curso…"
                  className="h-11 w-full rounded-xl border border-blue-200 bg-[#F8FBFF] pl-10 pr-3 text-sm text-gray-800 outline-none shadow-sm transition focus:border-[#2E75B6] focus:bg-white focus:ring-2 focus:ring-[#2E75B6]/15" />
              </label>
              <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                {([
                  ["TODOS", "Total", deberesDelParcial.length, "border-slate-200 bg-slate-50 text-slate-700"],
                  ["PENDIENTE", "Pendientes", deberesDelParcial.filter(d => d.estado === "PENDIENTE").length, "border-amber-200 bg-amber-50 text-amber-800"],
                  ["ENTREGADO", "Entregados", deberesDelParcial.filter(d => d.estado === "ENTREGADO").length, "border-blue-200 bg-blue-50 text-blue-800"],
                  ["REVISADO", "Revisados", deberesDelParcial.filter(d => d.estado === "REVISADO").length, "border-green-200 bg-green-50 text-green-800"],
                ] as const).map(([id, etiqueta, valor, color]) => (
                  <button key={id} type="button" onClick={() => setFiltroDeberes(id)} aria-pressed={filtroDeberes === id}
                    aria-label={`Ver ${etiqueta.toLocaleLowerCase("es")}: ${valor}`}
                    className={`rounded-xl border px-3 py-2.5 text-left transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/50 ${color} ${filtroDeberes === id ? "ring-2 ring-[#1F4E79] ring-offset-1 shadow-md" : ""}`}>
                    <p className="text-[10px] font-bold uppercase tracking-wide opacity-70">{etiqueta}</p>
                    <p className="mt-0.5 text-xl font-black">{valor}</p>
                    <p className={`mt-1 text-[9px] font-semibold ${filtroDeberes === id ? "opacity-80" : "opacity-0"}`}>Mostrando</p>
                  </button>
                ))}
              </div>
              <div className="mt-3 hidden md:block">
                <label className="relative block min-w-0 max-w-md">
                  <span className="sr-only">Buscar deber o materia</span>
                  <Search size={16} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" aria-hidden="true" />
                  <input type="search" value={busquedaDeberes} onChange={e => setBusquedaDeberes(e.target.value)} placeholder="Buscar deber, materia o curso"
                    className="h-10 w-full rounded-xl border border-gray-200 bg-gray-50 pl-9 pr-3 text-sm text-gray-800 outline-none transition focus:border-[#2E75B6] focus:bg-white focus:ring-2 focus:ring-[#2E75B6]/15" />
                </label>
              </div>
            </section>

            {deberesDelParcial.length === 0 ? (
              <EmptyState icon={FileUpIcon} title={`Sin deberes publicados en el parcial ${parcialDeberes}.`}
                description="Use las flechas para revisar los otros parciales." />
            ) : deberesPorMateria.length === 0 ? (
              <div className="rounded-2xl border border-dashed border-gray-300 bg-white px-4 py-8 text-center">
                <Search size={22} className="mx-auto text-gray-400" aria-hidden="true" />
                <p className="mt-2 text-sm font-semibold text-gray-700">No hay deberes que coincidan con la búsqueda o el filtro.</p>
                <button type="button" onClick={() => { setBusquedaDeberes(""); setFiltroDeberes("TODOS"); }} className="mt-2 text-xs font-semibold text-[#2E75B6] hover:underline">Limpiar filtros</button>
              </div>
            ) : (
              <div className="space-y-3">
                {deberesPorMateria.map(([materia, deberesMateria]) => {
                  const tema = temaMateria(materia);
                  const todosMateria = deberesDelParcial.filter(d => d.materia === materia);
                  const pendientes = todosMateria.filter(d => d.estado === "PENDIENTE").length;
                  const entregados = todosMateria.filter(d => d.estado === "ENTREGADO").length;
                  const revisados = todosMateria.filter(d => d.estado === "REVISADO").length;
                  const completados = entregados + revisados;
                  const abierta = materiaDeberesAbierta === materia;
                  return <section key={materia} className={`overflow-hidden rounded-2xl border bg-white shadow-sm transition-shadow ${tema.borde} ${abierta ? "shadow-md" : "hover:shadow-md"}`}>
                    <button type="button" onClick={() => { setMateriaDeberesAbierta(abierta ? null : materia); setEntregaDeberesAbierta(null); }} aria-expanded={abierta}
                      className="w-full p-3.5 text-left focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2E75B6]/40 sm:p-4">
                      <div className="flex items-center gap-3">
                        <span className={`flex h-11 w-11 flex-shrink-0 items-center justify-center rounded-xl bg-gradient-to-br text-white shadow-sm ${tema.barra}`}><Folder size={21} aria-hidden="true" /></span>
                        <span className="min-w-0 flex-1">
                          <span className={`block truncate text-sm font-extrabold sm:text-base ${tema.texto}`}>{materia}</span>
                          <span className="mt-0.5 block truncate text-[11px] text-gray-500">{deberesMateria[0].curso} · Parcial {parcialDeberes} · {todosMateria.length} deber{todosMateria.length === 1 ? "" : "es"}</span>
                        </span>
                        <span className="hidden items-center gap-1.5 sm:flex">
                          {pendientes > 0 && <span className="rounded-full bg-amber-50 px-2.5 py-1 text-[10px] font-bold text-amber-800">{pendientes} pendientes</span>}
                          {entregados > 0 && <span className="rounded-full bg-blue-50 px-2.5 py-1 text-[10px] font-bold text-blue-800">{entregados} entregados</span>}
                          {revisados > 0 && <span className="rounded-full bg-green-50 px-2.5 py-1 text-[10px] font-bold text-green-800">{revisados} revisados</span>}
                        </span>
                        <ChevronDown size={19} className={`flex-shrink-0 text-gray-400 transition-transform ${abierta ? "rotate-180" : ""}`} aria-hidden="true" />
                      </div>
                      <div className="mt-3 flex items-center gap-2">
                        <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-gray-100"><span className={`block h-full rounded-full bg-gradient-to-r ${tema.barra}`} style={{ width: `${todosMateria.length ? (completados / todosMateria.length) * 100 : 0}%` }} /></span>
                        <span className="text-[10px] font-semibold text-gray-500">{completados}/{todosMateria.length}</span>
                      </div>
                      <span className="mt-2 flex flex-wrap gap-1.5 sm:hidden">
                        {pendientes > 0 && <span className="rounded-full bg-amber-50 px-2 py-0.5 text-[9px] font-bold text-amber-800">{pendientes} pendientes</span>}
                        {entregados > 0 && <span className="rounded-full bg-blue-50 px-2 py-0.5 text-[9px] font-bold text-blue-800">{entregados} entregados</span>}
                        {revisados > 0 && <span className="rounded-full bg-green-50 px-2 py-0.5 text-[9px] font-bold text-green-800">{revisados} revisados</span>}
                      </span>
                    </button>
                    {abierta && <div className="border-t border-gray-100 bg-gray-50/70 p-2.5 sm:p-3">
                      <div className="grid grid-cols-1 items-start gap-2 lg:grid-cols-2">
                        {deberesMateria.map(en => <EntregaCard key={en.idEntrega} entrega={en} idEstudiante={idEstudiante!}
                          onSubido={recargarEntregas} toast={toast} tema={tema} abierta={entregaDeberesAbierta === en.idEntrega}
                          onToggle={() => setEntregaDeberesAbierta(actual => actual === en.idEntrega ? null : en.idEntrega)} />)}
                      </div>
                    </div>}
                  </section>;
                })}
              </div>
            )}
          </>}

          {!embed && !loading && hijoActivo && tab === "materias" && (
            <MisMateriasView idEstudiante={idEstudiante!} />
          )}

          {!embed && !loading && hijoActivo && tab === "calendar" && (
            <CalendarView rol={rol} embed onOpenRelated={item => setTab(item.tipo === "RECURSO" ? "materias" : "tareas")} />
          )}

          {!embed && !loading && hijoActivo && tab === "payments" && <>
            <div className="space-y-4">
              {vencidas.length > 0 && (
                <div className="bg-red-50 rounded-2xl border border-red-200 p-3.5 flex gap-2.5">
                  <AlertTriangle size={15} className="text-[#C62828] flex-shrink-0 mt-0.5" aria-hidden="true" />
                  <p className="text-xs text-red-700 leading-relaxed">
                    Tiene <strong>{vencidas.length} {vencidas.length === 1 ? "obligación vencida" : "obligaciones vencidas"} (${vencidas.reduce((s, o) => s + o.valor, 0).toFixed(2)})</strong>. Por favor regularice su pago.
                  </p>
                </div>
              )}

              <NuevoPagoForm idEstudiante={idEstudiante!} onPagado={recargarObligaciones} toast={toast} />

              {obligaciones.length === 0 ? (
                <EmptyState icon={DollarSign} title="Aún no tiene otras obligaciones de pago registradas." />
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
                  {obligaciones.map(o => (
                    <ObligacionCard key={o.idObligacion} obligacion={o} onPagado={recargarObligaciones} toast={toast} />
                  ))}
                </div>
              )}
            </div>
          </>}
        </div>
      </div>
    </div>
  );
}

// ── Tarjeta de entrega de deber (con subida de archivo si está pendiente) ───
// El estudiante y su representante comparten el mismo acceso — ambos pueden entregar.
function EntregaCard({ entrega, idEstudiante, onSubido, toast, tema, abierta, onToggle }: {
  entrega: EntregaResponse; idEstudiante: number; onSubido: () => Promise<boolean>;
  toast: ReturnType<typeof useToast>; tema: TemaMateria; abierta: boolean; onToggle: () => void;
}) {
  const [archivo, setArchivo] = useState<File | null>(null);
  const [enviando, setEnviando] = useState(false);
  const [confirmando, setConfirmando] = useState(false);
  const badge = ESTADO_ENTREGA_BADGE[entrega.estado];

  const enviar = () => {
    if (!archivo) return;
    setConfirmando(true);
  };

  const confirmarEnvio = async () => {
    if (!archivo) return;
    setEnviando(true);
    try {
      await tareasApi.subirEntrega(entrega.idTarea, idEstudiante, archivo);
      toast.success("Deber enviado a la docente correctamente");
      setArchivo(null);
      setConfirmando(false);
      if (!await onSubido()) toast.error("El deber se entregó, pero no se pudo actualizar el listado. No vuelva a enviarlo.");
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : "No se pudo subir el archivo.");
    } finally {
      setEnviando(false);
    }
  };

  return (
    <div className={`relative self-start overflow-hidden rounded-xl border bg-white shadow-sm ${entrega.estado === "PENDIENTE" ? "border-amber-200" : "border-gray-200"}`}>
      <button type="button" onClick={onToggle} aria-expanded={abierta}
        className="flex w-full items-center gap-3 p-3 text-left transition hover:bg-gray-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2E75B6]/40">
        <span className={`h-9 w-1 flex-shrink-0 rounded-full bg-gradient-to-b ${tema.barra}`} aria-hidden="true" />
        <span className="min-w-0 flex-1">
          <span className="block truncate text-sm font-bold text-[#1A1A1A]">{entrega.tituloTarea}</span>
          <span className="mt-0.5 flex items-center gap-1 text-[10px] text-gray-500"><Clock size={10} aria-hidden="true" />Vence {new Date(entrega.fechaLimite).toLocaleString("es-EC", { day:"2-digit", month:"short", hour:"2-digit", minute:"2-digit" })}</span>
        </span>
        {entrega.estado === "REVISADO" && entrega.nota != null && <span className={`flex-shrink-0 rounded-lg px-2 py-1 text-xs font-black ${tema.suave} ${tema.texto}`}>{entrega.nota.toLocaleString("es-EC", { maximumFractionDigits: 2 })}/10</span>}
        <span className="hidden flex-shrink-0 sm:inline-flex"><Badge v={badge.v}>{badge.label}</Badge></span>
        <ChevronDown size={17} className={`flex-shrink-0 text-gray-400 transition-transform ${abierta ? "rotate-180" : ""}`} aria-hidden="true" />
      </button>

      {abierta && <div className="border-t border-gray-100 p-3 sm:p-4">
        <div className="mb-3 flex flex-wrap items-center gap-1.5">
          <span className="sm:hidden"><Badge v={badge.v}>{badge.label}</Badge></span>
          <span className={`rounded-full px-2 py-1 text-[9px] font-bold uppercase tracking-wide ${tema.suave} ${tema.texto}`}>Parcial {entrega.parcial}</span>
          <span className="rounded-full bg-gray-100 px-2 py-1 text-[9px] font-semibold text-gray-600">{entrega.curso}</span>
          <span className="ml-auto text-[10px] font-semibold text-gray-500">{entrega.puntaje} pts</span>
        </div>

        {entrega.estado === "PENDIENTE" && (
          <div className="space-y-2">
            <FileUpload accept=".pdf,.doc,.docx,.zip,.jpg,.jpeg,.png,.webp" mobileAccept="*/*" mobileGallery maxSizeMb={15} value={archivo}
              onFileSelected={setArchivo} disabled={enviando} label="Adjuntar tarea (PDF, Word, imagen o ZIP)" mobileLabel="Adjuntar archivo desde el celular" />
            <Btn size="sm" onClick={enviar} disabled={!archivo || enviando} className="w-full">
              {enviando ? <Loader2 size={13} className="animate-spin" aria-hidden="true" /> : <Send size={13} aria-hidden="true" />}
              Confirmar y enviar a la docente
            </Btn>
          </div>
        )}

        {entrega.estado !== "PENDIENTE" && (
          <div className="space-y-2 text-xs text-gray-600">
            {entrega.estado === "REVISADO" && (
              <div className="flex items-center justify-between gap-3 rounded-xl border border-blue-200 bg-[#EAF2FB] px-3 py-2.5">
                <span className="font-semibold text-[#1F4E79]">Calificación del deber</span>
                <span className="whitespace-nowrap text-base font-bold text-[#1F4E79]">{entrega.nota != null ? `${entrega.nota.toLocaleString("es-EC", { maximumFractionDigits: 2 })} / 10` : "Sin nota"}</span>
              </div>
            )}
            <p className="flex min-w-0 items-center gap-1"><CheckCircle2 size={12} className="flex-shrink-0 text-[#2E7D32]" aria-hidden="true" /><span className="truncate">{entrega.archivoNombreOriginal}</span></p>
            {entrega.observacionDocente && <p className="italic text-gray-600">"{entrega.observacionDocente}"</p>}
          </div>
        )}
      </div>}
      {confirmando && archivo && (
        <Modal title="Confirmar entrega definitiva" onClose={() => !enviando && setConfirmando(false)} size="sm">
          <div className="space-y-4">
            <div className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-950">
              <p className="font-semibold">Archivo seleccionado</p>
              <p className="mt-1 break-all text-xs">{archivo.name}</p>
            </div>
            <p className="text-sm leading-relaxed text-gray-700">Al confirmar, se enviará a la docente y <strong>ya no podrá editar ni reemplazar este archivo</strong>.</p>
            <div className="flex justify-end gap-2">
              <Btn type="button" variant="secondary" onClick={() => setConfirmando(false)} disabled={enviando}>Volver</Btn>
              <Btn type="button" onClick={() => void confirmarEnvio()} disabled={enviando}>
                {enviando ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Send size={14} aria-hidden="true" />}
                Sí, enviar definitivamente
              </Btn>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}

// ── Registrar un pago nuevo eligiendo el motivo (rubro) directamente — no depende de que un ─
// admin haya generado antes la obligación de este estudiante; se genera sola con el valor del rubro.
const OTRO_MOTIVO_NOMBRE = "Otro (especifique)";

interface NuevoPagoData {
  idRubro: number | "";
  motivoLibre: string;
  montoLibre: string;
  nombreCuenta: string;
  asunto: string;
  numeroTransaccion: string;
  fechaTransferencia: string;
}

function nuevoPagoErrors(f: NuevoPagoData, esOtro: boolean): Partial<Record<keyof NuevoPagoData, string>> {
  const e: Partial<Record<keyof NuevoPagoData, string>> = {};
  if (!f.idRubro) e.idRubro = "Seleccione un motivo de pago";
  if (esOtro) {
    if (f.motivoLibre.trim().length < 4) e.motivoLibre = "Describa el motivo (mín. 4 caracteres)";
    const monto = Number(f.montoLibre);
    if (!f.montoLibre.trim() || isNaN(monto) || monto <= 0) e.montoLibre = "Ingrese un monto válido mayor a 0";
  }
  if (f.nombreCuenta.trim().length < 4) e.nombreCuenta = "Ingrese el nombre de la cuenta de origen";
  if (!esOtro && f.asunto.trim().length < 4) e.asunto = "Ingrese el asunto (mín. 4 caracteres)";
  if (f.numeroTransaccion.trim().length < 3) e.numeroTransaccion = "Ingrese el número de transacción";
  if (!f.fechaTransferencia) e.fechaTransferencia = "Seleccione la fecha de la transferencia";
  return e;
}

const NUEVO_PAGO_EMPTY: NuevoPagoData = {
  idRubro: "", motivoLibre: "", montoLibre: "", nombreCuenta: "", asunto: "",
  numeroTransaccion: "", fechaTransferencia: new Date().toISOString().slice(0, 10),
};

function NuevoPagoForm({ idEstudiante, onPagado, toast }: {
  idEstudiante: number; onPagado: () => void; toast: ReturnType<typeof useToast>;
}) {
  const [mostrarForm, setMostrarForm] = useState(false);
  const [rubros, setRubros] = useState<RubroResponse[]>([]);
  const [form, setForm] = useState<NuevoPagoData>(NUEVO_PAGO_EMPTY);
  const [touched, setTouched] = useState<Partial<Record<keyof NuevoPagoData, boolean>>>({});
  const [attempted, setAttempted] = useState(false);
  const [comprobante, setComprobante] = useState<File | null>(null);
  const [comprobanteTocado, setComprobanteTocado] = useState(false);
  const [enviando, setEnviando] = useState(false);

  useEffect(() => {
    if (mostrarForm && rubros.length === 0) {
      finanzasApi.rubros().then(setRubros).catch(() => toast.error("No se pudieron cargar los motivos de pago."));
    }
  }, [mostrarForm]); // eslint-disable-line react-hooks/exhaustive-deps

  const idBase = "pago-nuevo";
  const rubroSeleccionado = rubros.find(r => r.idRubro === form.idRubro);
  const esOtro = rubroSeleccionado?.nombre === OTRO_MOTIVO_NOMBRE;

  const set = <K extends keyof NuevoPagoData>(key: K, value: NuevoPagoData[K]) => {
    setForm(p => ({ ...p, [key]: value }));
    setTouched(p => ({ ...p, [key]: true }));
  };

  const errors = nuevoPagoErrors(form, esOtro);
  const err = (key: keyof NuevoPagoData) => (touched[key] || attempted) ? errors[key] : undefined;
  const cls = (key: keyof NuevoPagoData, base: string) => {
    if (!touched[key] && !attempted) return base;
    if (errors[key]) return `${base} is-invalid`;
    const v = form[key];
    return String(v).trim().length > 0 ? `${base} is-valid` : base;
  };
  const comprobanteInvalido = (comprobanteTocado || attempted) && !comprobante;
  const allOk = Object.keys(errors).length === 0 && comprobante != null;

  const limpiar = () => {
    setForm(NUEVO_PAGO_EMPTY);
    setTouched({});
    setAttempted(false);
    setComprobante(null);
    setComprobanteTocado(false);
  };

  const enviar = async (e: React.FormEvent) => {
    e.preventDefault();
    setAttempted(true);
    setComprobanteTocado(true);
    if (!allOk) return;
    setEnviando(true);
    try {
      await finanzasApi.subirComprobante({
        idRubro: Number(form.idRubro), idEstudiante, banco: form.nombreCuenta.trim(),
        asunto: (esOtro ? form.motivoLibre : form.asunto).trim(),
        numeroReferencia: form.numeroTransaccion.trim(), fechaPago: form.fechaTransferencia,
        valorPagado: esOtro ? Number(form.montoLibre) : undefined,
        comprobante: comprobante!,
      });
      toast.success("Comprobante enviado. Un administrador lo revisará pronto.");
      setMostrarForm(false);
      limpiar();
      onPagado();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo enviar el comprobante.");
    } finally {
      setEnviando(false);
    }
  };

  return (
    <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-4">
      {!mostrarForm ? (
        <div className="flex items-center justify-between gap-3">
          <div>
            <p className="text-sm font-semibold text-[#1A1A1A]">Registrar un pago por transferencia</p>
            <p className="text-xs text-gray-600 mt-0.5">Matrícula, mensualidad, uniforme u otro motivo — no necesita esperar a que administración lo registre primero.</p>
          </div>
          <Btn size="sm" onClick={() => setMostrarForm(true)} className="flex-shrink-0">
            <Upload size={13} aria-hidden="true" />Nuevo pago
          </Btn>
        </div>
      ) : (
        <div className="matricula-form">
          <form onSubmit={enviar} className="card border-0" noValidate>
            <div className="card-body p-0 d-flex flex-column gap-3">
              <p className="text-sm font-semibold text-[#1A1A1A] mb-0">Registrar un pago por transferencia</p>

              <div>
                <label htmlFor={`${idBase}-motivo`} className="form-label">Motivo de pago</label>
                <select id={`${idBase}-motivo`} className={cls("idRubro", "form-select")} disabled={enviando}
                  value={form.idRubro} onChange={e => set("idRubro", e.target.value ? Number(e.target.value) : "")}>
                  <option value="">Seleccione…</option>
                  {rubros.map(r => (
                    <option key={r.idRubro} value={r.idRubro}>
                      {r.nombre}{r.nombre !== OTRO_MOTIVO_NOMBRE ? ` — $${r.valor.toFixed(2)}` : ""}
                    </option>
                  ))}
                </select>
                {err("idRubro") ? (
                  <div className="invalid-feedback d-block">{err("idRubro")}</div>
                ) : rubroSeleccionado && !esOtro ? (
                  <div className="form-text">Monto a pagar: <strong>${rubroSeleccionado.valor.toFixed(2)}</strong></div>
                ) : null}
              </div>

              {esOtro && (
                <div>
                  <label htmlFor={`${idBase}-motivo-libre`} className="form-label">Especifique el motivo</label>
                  <input id={`${idBase}-motivo-libre`} type="text" className={cls("motivoLibre", "form-control")}
                    maxLength={150} placeholder="Ej. Cuota de excursión, carnet, multa por daño de material…"
                    value={form.motivoLibre} onChange={e => set("motivoLibre", e.target.value)} disabled={enviando} />
                  {err("motivoLibre") && <div className="invalid-feedback d-block">{err("motivoLibre")}</div>}
                </div>
              )}

              {esOtro && (
                <div>
                  <label htmlFor={`${idBase}-monto-libre`} className="form-label">Monto a pagar</label>
                  <div className="input-group">
                    <span className="input-group-text">$</span>
                    <input id={`${idBase}-monto-libre`} type="number" min="0.01" step="0.01"
                      className={cls("montoLibre", "form-control")}
                      value={form.montoLibre} onChange={e => set("montoLibre", e.target.value)} disabled={enviando} />
                  </div>
                  {err("montoLibre") && <div className="invalid-feedback d-block">{err("montoLibre")}</div>}
                </div>
              )}

              <div>
                <label htmlFor={`${idBase}-cuenta`} className="form-label">Nombre de la cuenta</label>
                <input id={`${idBase}-cuenta`} type="text" className={cls("nombreCuenta", "form-control")} maxLength={60}
                  placeholder="Ej. Banco Pichincha — Juan Pérez"
                  value={form.nombreCuenta} onChange={e => set("nombreCuenta", e.target.value)} disabled={enviando} />
                {err("nombreCuenta") && <div className="invalid-feedback d-block">{err("nombreCuenta")}</div>}
              </div>

              {!esOtro && (
                <div>
                  <label htmlFor={`${idBase}-asunto`} className="form-label">Asunto</label>
                  <input id={`${idBase}-asunto`} type="text" className={cls("asunto", "form-control")} maxLength={150}
                    placeholder="Ej. Pago de pensión"
                    value={form.asunto} onChange={e => set("asunto", e.target.value)} disabled={enviando} />
                  {err("asunto") && <div className="invalid-feedback d-block">{err("asunto")}</div>}
                </div>
              )}

              <div>
                <label htmlFor={`${idBase}-numero`} className="form-label">Número de transacción</label>
                <input id={`${idBase}-numero`} type="text" className={cls("numeroTransaccion", "form-control")} maxLength={50}
                  value={form.numeroTransaccion} onChange={e => set("numeroTransaccion", e.target.value)} disabled={enviando} />
                {err("numeroTransaccion") && <div className="invalid-feedback d-block">{err("numeroTransaccion")}</div>}
              </div>

              <div>
                <label htmlFor={`${idBase}-fecha`} className="form-label">Fecha de la transferencia</label>
                <DateField id={`${idBase}-fecha`} className={cls("fechaTransferencia", "form-control")}
                  value={form.fechaTransferencia} onChange={v => set("fechaTransferencia", v)}
                  maxDate={new Date()} disabled={enviando} />
                {err("fechaTransferencia") && <div className="invalid-feedback d-block">{err("fechaTransferencia")}</div>}
              </div>

              <div>
                <label htmlFor={`${idBase}-archivo`} className="form-label">Subir comprobante de transferencia</label>
                <input id={`${idBase}-archivo`} type="file"
                  className={`form-control ${comprobanteInvalido ? "is-invalid" : comprobante ? "is-valid" : ""}`}
                  accept=".jpg,.jpeg,.png,.webp,.pdf" disabled={enviando}
                  onChange={e => { setComprobante(e.target.files?.[0] ?? null); setComprobanteTocado(true); }} />
                {comprobanteInvalido ? (
                  <div className="invalid-feedback d-block">Adjunte la imagen o PDF del comprobante</div>
                ) : comprobante ? (
                  <div className="form-text">{comprobante.name} · {(comprobante.size / 1024).toFixed(0)} KB</div>
                ) : null}
              </div>

              <div className="d-flex gap-2 pt-1">
                <button type="button" className="btn btn-outline-secondary flex-fill" disabled={enviando}
                  onClick={() => { setMostrarForm(false); limpiar(); }}>
                  Cancelar
                </button>
                <button type="submit" className={`btn ${attempted && !allOk ? "btn-danger" : "btn-primary"} flex-fill`} disabled={enviando}>
                  {enviando ? "Enviando…" : attempted && !allOk ? "Corrija los campos marcados" : "Subir"}
                </button>
              </div>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}

// ── Tarjeta de obligación de pago (con subida de comprobante por transferencia) ─
// El estudiante y su representante comparten el mismo acceso — ambos pueden pagar.
function ObligacionCard({ obligacion: o, onPagado, toast }: {
  obligacion: ObligacionResponse; onPagado: () => void; toast: ReturnType<typeof useToast>;
}) {
  const hoy = new Date().toISOString().slice(0, 10);
  const [mostrarForm, setMostrarForm] = useState(false);
  const [nombreCuenta, setNombreCuenta] = useState("");
  const [asunto, setAsunto] = useState("");
  const [numeroTransaccion, setNumeroTransaccion] = useState("");
  const [fechaTransferencia, setFechaTransferencia] = useState(hoy);
  const [comprobante, setComprobante] = useState<File | null>(null);
  const [enviando, setEnviando] = useState(false);

  const cfg = PAYMENT_CFG[ESTADO_TO_STATUS[o.estado]];
  const Icon = cfg.icon;
  const obligacionPendiente = o.estado === "PENDIENTE" || o.estado === "VENCIDO";
  const yaEnRevision = o.pago?.estadoRevision === "EN_REVISION";
  const idBase = `pago-${o.idObligacion}`;

  const enviar = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!comprobante || !nombreCuenta.trim() || !asunto.trim() || !numeroTransaccion.trim() || !fechaTransferencia) return;
    setEnviando(true);
    try {
      await finanzasApi.subirComprobante({
        idObligacion: o.idObligacion, valorPagado: o.valor, banco: nombreCuenta.trim(),
        asunto: asunto.trim(), numeroReferencia: numeroTransaccion.trim(),
        fechaPago: fechaTransferencia, comprobante,
      });
      toast.success("Comprobante enviado. Un administrador lo revisará pronto.");
      setMostrarForm(false);
      setNombreCuenta(""); setAsunto(""); setNumeroTransaccion(""); setFechaTransferencia(hoy); setComprobante(null);
      onPagado();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo enviar el comprobante.");
    } finally {
      setEnviando(false);
    }
  };

  return (
    <div className={`bg-white rounded-2xl border p-4 shadow-sm ${o.estado === "VENCIDO" ? "border-red-200" : "border-gray-200"}`}>
      <div className="flex items-center justify-between">
        <div>
          <p className="text-sm font-semibold text-[#1A1A1A]">{o.rubro}</p>
          <p className="text-xs text-gray-600">Vence: {o.fechaVencimiento}</p>
        </div>
        <div className="text-right">
          <p className="text-sm font-bold font-mono text-[#1A1A1A]">${o.valor.toFixed(2)}</p>
          <Badge v={cfg.badge}><Icon size={10} aria-hidden="true" />{cfg.label}</Badge>
        </div>
      </div>

      {yaEnRevision && (
        <p className="text-[11px] text-amber-600 mt-2">Comprobante enviado, en revisión por administración.</p>
      )}

      {obligacionPendiente && !yaEnRevision && (
        <div className="mt-3">
          {!mostrarForm ? (
            <Btn size="sm" variant="secondary" onClick={() => setMostrarForm(true)} className="w-full">
              <Upload size={13} aria-hidden="true" />Pagar por transferencia
            </Btn>
          ) : (
            // Formulario en Bootstrap 5 (a pedido explícito) — escopado bajo ".matricula-form"
            // (ver src/styles/forms-scoped.css) para que los estilos no afecten al resto de la app.
            <div className="matricula-form">
              <form onSubmit={enviar} className="card border-0">
                <div className="card-body p-0 pt-2">
                  <div className="mb-3">
                    <label htmlFor={`${idBase}-cuenta`} className="form-label">Nombre de la cuenta</label>
                    <input id={`${idBase}-cuenta`} type="text" className="form-control" required maxLength={60}
                      placeholder="Ej. Banco Pichincha — Juan Pérez"
                      value={nombreCuenta} onChange={e => setNombreCuenta(e.target.value)} disabled={enviando} />
                  </div>

                  <div className="row">
                    <div className="col-md-6 mb-3">
                      <label htmlFor={`${idBase}-asunto`} className="form-label">Asunto</label>
                      <input id={`${idBase}-asunto`} type="text" className="form-control" required maxLength={150}
                        placeholder="Ej. Pago de pensión"
                        value={asunto} onChange={e => setAsunto(e.target.value)} disabled={enviando} />
                    </div>
                    <div className="col-md-6 mb-3">
                      <label htmlFor={`${idBase}-numero`} className="form-label">Número de transacción</label>
                      <input id={`${idBase}-numero`} type="text" className="form-control" required maxLength={50}
                        value={numeroTransaccion} onChange={e => setNumeroTransaccion(e.target.value)} disabled={enviando} />
                    </div>
                  </div>

                  <div className="mb-3">
                    <label htmlFor={`${idBase}-fecha`} className="form-label">Fecha de la transferencia</label>
                    <DateField id={`${idBase}-fecha`} className="form-control" value={fechaTransferencia}
                      onChange={setFechaTransferencia} maxDate={new Date()} disabled={enviando} />
                  </div>

                  <div className="mb-3">
                    <label htmlFor={`${idBase}-archivo`} className="form-label">Subir comprobante de transferencia</label>
                    <input id={`${idBase}-archivo`} type="file" className="form-control"
                      accept=".jpg,.jpeg,.png,.webp,.pdf" required disabled={enviando}
                      onChange={e => setComprobante(e.target.files?.[0] ?? null)} />
                    {comprobante && (
                      <div className="form-text">{comprobante.name} · {(comprobante.size / 1024).toFixed(0)} KB</div>
                    )}
                  </div>

                  <div className="d-flex gap-2">
                    <button type="button" className="btn btn-outline-secondary flex-fill" disabled={enviando}
                      onClick={() => setMostrarForm(false)}>
                      Cancelar
                    </button>
                    <button type="submit" className="btn btn-primary flex-fill" disabled={enviando || !comprobante}>
                      {enviando ? "Enviando…" : "Subir"}
                    </button>
                  </div>
                </div>
              </form>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
