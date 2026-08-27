import { useEffect, useMemo, useState } from "react";
import {
  BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Cell,
} from "recharts";
import { AlertCircle, AlertTriangle, BarChart3, BookOpen, CalendarDays, CheckCircle2, ChevronLeft, ChevronRight, DollarSign, GraduationCap, Home, IdCard, Loader2, MessageSquare, Search, ShieldCheck, TrendingUp, Users, UserPlus } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { ApiError } from "../../api/client";
import {
  dashboard as dashboardApi,
  type ResumenDashboard,
} from "../../api/sagab";
import { EmptyState } from "../components/EmptyState";
import { KpiCard } from "../components/KpiCard";
import { AusenciasDrilldown } from "../components/AusenciasDrilldown";
import { MensajesDrilldown } from "../components/MensajesDrilldown";
import { MoraDrilldown } from "../components/MoraDrilldown";
import { PromedioDrilldown } from "../components/PromedioDrilldown";
import { TopBar } from "../components/TopBar";
import { barColor } from "../helpers";
import type { RolSistema } from "../../api/auth";
import { useAsignaciones } from "../hooks/useAsignaciones";
import { temaDeMateria } from "../contextoDocente";
import { useToast } from "../components/Toast";

const ChartTooltip = ({ active, payload, label }: { active?: boolean; payload?: { value: number }[]; label?: string }) => {
  if (!active || !payload?.length) return null;
  return (
    <div className="bg-white border border-gray-200 rounded-lg px-3 py-2 shadow-lg text-sm">
      <p className="font-semibold text-gray-700">{label}</p>
      <p className="text-[#1F4E79]">Promedio: <strong>{payload[0].value}</strong></p>
    </div>
  );
};

function MisClasesDocente() {
  const toast = useToast();
  const { opciones, idAsignacion, setIdAsignacion, error, loading, recargar } = useAsignaciones();
  const [busqueda, setBusqueda] = useState("");
  const [curso, setCurso] = useState("TODOS");
  const [pagina, setPagina] = useState(0);
  const activas = opciones.filter(a => a.periodoActivo);
  const clases = (activas.length > 0 ? activas : opciones).slice().sort((a, b) =>
    a.nivel.localeCompare(b.nivel, "es", { numeric: true })
      || a.seccion.localeCompare(b.seccion, "es")
      || a.materia.localeCompare(b.materia, "es"));
  const cursos = useMemo(() => {
    const unicos = new Map<string, string>();
    clases.forEach(clase => unicos.set(`${clase.nivel}|${clase.seccion}`, `${clase.nivel} · Paralelo ${clase.seccion}`));
    return [...unicos.entries()];
  }, [clases]);
  const filtradas = useMemo(() => {
    const texto = busqueda.trim().toLocaleLowerCase("es");
    return clases.filter(clase => {
      const coincideCurso = curso === "TODOS" || `${clase.nivel}|${clase.seccion}` === curso;
      const coincideTexto = !texto || `${clase.materia} ${clase.nivel} ${clase.seccion}`.toLocaleLowerCase("es").includes(texto);
      return coincideCurso && coincideTexto;
    });
  }, [busqueda, clases, curso]);
  const porPagina = 8;
  const totalPaginas = Math.max(1, Math.ceil(filtradas.length / porPagina));
  const paginaSegura = Math.min(pagina, totalPaginas - 1);
  const visibles = filtradas.slice(paginaSegura * porPagina, (paginaSegura + 1) * porPagina);

  useEffect(() => setPagina(0), [busqueda, curso]);

  const seleccionar = (id: number) => {
    const clase = clases.find(a => a.idAsignacion === id);
    setIdAsignacion(id);
    if (clase) toast.success(`Clase activa: ${clase.materia} · ${clase.nivel} ${clase.seccion}`);
  };

  return <section id="mis-clases" aria-labelledby="titulo-mis-clases" className="overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-sm">
    <header className="border-b border-gray-100 bg-gradient-to-r from-[#F5F9FD] to-white px-4 py-4 sm:px-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div><p className="text-[10px] font-bold uppercase tracking-[0.16em] text-[#2E75B6]">Contexto de trabajo</p><h2 id="titulo-mis-clases" className="mt-0.5 text-lg font-bold text-gray-900">Mis clases</h2><p className="text-xs text-gray-600">Elija una clase y quedará prefijada en todos los módulos.</p></div>
        <div className="flex items-center gap-2 text-xs"><span className="rounded-full bg-[#EAF2FB] px-2.5 py-1 font-bold text-[#1F4E79]">{clases.length} clase{clases.length === 1 ? "" : "s"}</span><span className="rounded-full bg-gray-100 px-2.5 py-1 font-semibold text-gray-600">{cursos.length} curso{cursos.length === 1 ? "" : "s"}</span>{idAsignacion && <span className="inline-flex items-center gap-1 rounded-full bg-green-50 px-2.5 py-1 font-semibold text-green-800"><CheckCircle2 size={12} />Prefijada</span>}</div>
      </div>
    </header>
    {error && <div role="alert" className="flex items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700"><span>{error}</span><button type="button" onClick={() => void recargar()} className="font-semibold underline">Reintentar</button></div>}
    {loading && <div className="rounded-xl border border-gray-200 bg-white p-8 text-center text-sm text-gray-500"><Loader2 size={18} className="mr-2 inline-block animate-spin" />Cargando sus clases…</div>}
    {!loading && !error && clases.length === 0 && <EmptyState icon={GraduationCap} title="Todavía no tiene clases asignadas." description="Solicite a Secretaría que registre sus materias, cursos y paralelos." />}
    {!loading && clases.length > 0 && <div className="p-3 sm:p-4">
      <div className="mb-3 grid grid-cols-1 gap-2 sm:grid-cols-[minmax(0,1fr)_220px]">
        <label className="relative block"><span className="sr-only">Buscar una clase</span><Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" /><input value={busqueda} onChange={e => setBusqueda(e.target.value)} placeholder="Buscar materia o curso…" className="h-10 w-full rounded-xl border border-gray-200 bg-gray-50 pl-9 pr-3 text-sm outline-none transition focus:border-[#2E75B6] focus:bg-white focus:ring-2 focus:ring-[#2E75B6]/15" /></label>
        <label><span className="sr-only">Filtrar por curso y paralelo</span><select value={curso} onChange={e => setCurso(e.target.value)} className="h-10 w-full rounded-xl border border-gray-200 bg-gray-50 px-3 text-sm font-medium text-gray-700 outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/15"><option value="TODOS">Todos los cursos</option>{cursos.map(([valor, etiqueta]) => <option key={valor} value={valor}>{etiqueta}</option>)}</select></label>
      </div>

      {filtradas.length === 0 ? <div className="rounded-xl border border-dashed border-gray-200 bg-gray-50 px-4 py-8 text-center"><p className="text-sm font-semibold text-gray-700">No se encontraron clases</p><button type="button" onClick={() => { setBusqueda(""); setCurso("TODOS"); }} className="mt-1 text-xs font-semibold text-[#2E75B6] hover:underline">Limpiar búsqueda</button></div> : <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
      {visibles.map(clase => {
        const tema = temaDeMateria(clase.materia);
        const activa = idAsignacion === clase.idAsignacion;
        return <button key={clase.idAsignacion} type="button" onClick={() => seleccionar(clase.idAsignacion)} aria-pressed={activa}
          className={`group relative min-h-[108px] overflow-hidden rounded-xl border bg-white text-left transition-all duration-200 hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/50 ${activa ? `shadow-md ring-2 ring-[#1F4E79] ${tema.borde}` : "border-gray-200 shadow-sm"}`}>
          <div className={`absolute inset-y-0 left-0 w-1 bg-gradient-to-b ${tema.gradiente}`} aria-hidden="true" />
          <div className="flex h-full flex-col p-3 pl-4">
            <div className="flex items-start gap-2.5">
              <span className={`flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-lg ${tema.suave} ${tema.texto}`}><BookOpen size={16} aria-hidden="true" /></span>
              <div className="min-w-0 flex-1"><h3 className={`line-clamp-2 text-sm font-extrabold leading-tight ${tema.texto}`}>{clase.materia}</h3><p className="mt-1 truncate text-[11px] font-semibold text-gray-700">{clase.nivel} · Paralelo {clase.seccion}</p></div>
              {activa ? <span title="Clase activa" className="flex h-6 w-6 flex-shrink-0 items-center justify-center rounded-full bg-green-100 text-green-700"><CheckCircle2 size={14} /></span> : <span className="mt-1 h-2 w-2 flex-shrink-0 rounded-full bg-gray-200 transition group-hover:bg-[#2E75B6]" />}
            </div>
            <div className="mt-auto flex items-center justify-between gap-2 pt-2"><span className="text-[10px] text-gray-500">{clase.anioLectivo}</span><span className={`text-[10px] font-bold ${activa ? "text-green-700" : "text-gray-400 group-hover:text-[#2E75B6]"}`}>{activa ? "Clase activa" : "Seleccionar"}</span></div>
          </div>
        </button>;
      })}
      </div>}

      {filtradas.length > porPagina && <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-gray-100 pt-3"><p className="text-xs text-gray-500">Mostrando {paginaSegura * porPagina + 1}–{Math.min((paginaSegura + 1) * porPagina, filtradas.length)} de {filtradas.length}</p><div className="flex items-center gap-1"><button type="button" onClick={() => setPagina(p => Math.max(0, p - 1))} disabled={paginaSegura === 0} aria-label="Página anterior" className="flex h-8 w-8 items-center justify-center rounded-lg border border-gray-200 text-gray-600 disabled:cursor-not-allowed disabled:opacity-35 hover:not-disabled:bg-[#EAF2FB]"><ChevronLeft size={15} /></button><span className="min-w-16 text-center text-xs font-semibold text-gray-600">{paginaSegura + 1} / {totalPaginas}</span><button type="button" onClick={() => setPagina(p => Math.min(totalPaginas - 1, p + 1))} disabled={paginaSegura >= totalPaginas - 1} aria-label="Página siguiente" className="flex h-8 w-8 items-center justify-center rounded-lg border border-gray-200 text-gray-600 disabled:cursor-not-allowed disabled:opacity-35 hover:not-disabled:bg-[#EAF2FB]"><ChevronRight size={15} /></button></div></div>}
    </div>}
  </section>;
}

export function DashboardView({ rol }: { rol: RolSistema }) {
  const navigate = useNavigate();
  const [resumen, setResumen] = useState<ResumenDashboard | null>(null);
  const [loading, setLoading] = useState(true);
  const [errorApi, setErrorApi] = useState<string | null>(null);
  const [moraAbierta, setMoraAbierta] = useState(false);
  const [promedioAbierto, setPromedioAbierto] = useState(false);
  const [ausenciasAbiertas, setAusenciasAbiertas] = useState(false);
  const [mensajesAbiertos, setMensajesAbiertos] = useState(false);

  useEffect(() => {
    setLoading(true);
    setErrorApi(null);
    dashboardApi.resumen()
      .then(setResumen)
      .catch(e => setErrorApi(e instanceof ApiError ? e.message : "No se pudieron cargar los indicadores."))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    const actualizarMensajes = () => {
      dashboardApi.resumen().then(setResumen).catch(() => {});
    };
    window.addEventListener("sagab:mensajes-actualizados", actualizarMensajes);
    return () => window.removeEventListener("sagab:mensajes-actualizados", actualizarMensajes);
  }, []);

  const rendimiento = resumen?.rendimientoPorParalelo ?? [];
  const mostrarMensajesPendientes = rol === "DOCENTE" || rol === "AUDITOR";
  const mostrarIndicadoresInstitucionales = rol !== "DOCENTE";
  const accionesRapidas = {
    SUPER_ADMIN: [
      { label: "Matrícula", path: "/matricula", icon: UserPlus },
      { label: "Financiero", path: "/financial", icon: DollarSign },
      { label: "Personal", path: "/personal", icon: IdCard },
      { label: "Gestión de cuentas", path: "/gestion-cuentas", icon: ShieldCheck },
    ],
    ADMIN: [
      { label: "Matrícula", path: "/matricula", icon: UserPlus },
      { label: "Asistencia", path: "/attendance", icon: Users },
      { label: "Financiero", path: "/financial", icon: DollarSign },
      { label: "Personal", path: "/personal", icon: IdCard },
    ],
    DOCENTE: [],
    DECE: [
      { label: "Alertas", path: "/deceAlertas", icon: AlertTriangle },
      { label: "Calendario", path: "/calendar", icon: CalendarDays },
    ],
    AUDITOR: [
      { label: "Auditoría", path: "/auditoria", icon: BarChart3 },
      { label: "Inicio", path: "/dashboard", icon: Home },
    ],
    REPRESENTANTE: [],
    ESTUDIANTE: [],
  }[rol];
  return (
    <div>
      <TopBar title={rol === "DOCENTE" ? "Inicio docente" : "Panel de Control"}
        subtitle={rol === "DOCENTE" ? "Seleccione la clase con la que va a trabajar" : "Resumen institucional"} />
      <div className="space-y-6 p-4 sm:p-6">
        {errorApi && (
          <div role="alert" className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
            <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />{errorApi}
          </div>
        )}

        {/* KPIs */}
        <div>
          <p className={`${rol === "DOCENTE" ? "mb-2 text-[10px]" : "mb-3 text-xs"} font-semibold text-gray-600 uppercase tracking-widest`}>Indicadores del día</p>
          <div className={`grid grid-cols-1 sm:grid-cols-2 ${rol === "DOCENTE" ? "max-w-2xl gap-3" : "gap-4 lg:grid-cols-4"}`} aria-live="polite" aria-busy={loading}>
            {mostrarIndicadoresInstitucionales && <KpiCard label="Estudiantes en mora" value={loading ? "…" : (resumen?.estudiantesEnMora ?? 0)}
              icon={AlertTriangle} accent="red" alert={!loading && (resumen?.estudiantesEnMora ?? 0) > 0}
              onClick={() => setMoraAbierta(true)} />}
            {mostrarIndicadoresInstitucionales && <KpiCard label="Promedio institucional"
              value={loading ? "…" : (resumen?.promedioInstitucional != null ? resumen.promedioInstitucional.toFixed(1) : "--")}
              icon={TrendingUp} accent="blue" onClick={() => setPromedioAbierto(true)} />}
            <KpiCard label="Ausencias hoy" value={loading ? "…" : (resumen?.ausenciasHoy ?? 0)} icon={Users} accent="amber"
              compact={rol === "DOCENTE"} onClick={() => setAusenciasAbiertas(true)} />
            {mostrarMensajesPendientes && (
              <KpiCard label="Mensajes pendientes" value={loading ? "…" : (resumen?.mensajesPendientes ?? 0)} icon={MessageSquare} accent="blue"
                compact={rol === "DOCENTE"} onClick={() => setMensajesAbiertos(true)} />
            )}
          </div>
        </div>

        {rol === "DOCENTE" && <MisClasesDocente />}

        {accionesRapidas.length > 0 && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-5">
            <div className="flex items-center justify-between mb-4">
              <div>
                <h2 className="text-base font-semibold text-[#1A1A1A]">Accesos rápidos</h2>
                <p className="text-sm text-gray-600">Ir directo a los módulos más usados</p>
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
              {accionesRapidas.map(({ label, path, icon: Icon }) => (
                <button key={path} type="button" onClick={() => navigate(path)} className="flex items-center justify-between rounded-lg border border-gray-200 bg-[#F8FAFC] px-3 py-3 text-left transition hover:border-[#2E75B6] hover:bg-[#EAF2FB]">
                  <span className="flex items-center gap-2">
                    <span className="rounded-md bg-white p-2 shadow-sm">
                      <Icon size={15} className="text-[#2E75B6]" aria-hidden="true" />
                    </span>
                    <span className="text-sm font-semibold text-[#1A1A1A]">{label}</span>
                  </span>
                  <span className="text-xs text-gray-500">Abrir</span>
                </button>
              ))}
            </div>
          </div>
        )}

        {/* Chart institucional: no se expone al rol docente. */}
        {mostrarIndicadoresInstitucionales && <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm sm:p-6">
          <div className="flex items-center justify-between mb-5">
            <div>
              <h2 className="text-base font-semibold text-[#1A1A1A]">Rendimiento por paralelo</h2>
              <p className="text-sm text-gray-600">Promedio general</p>
            </div>
            {rendimiento.length > 0 && (
              <div className="flex items-center gap-4 text-xs text-gray-500">
                <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-[#2E7D32] inline-block" /> ≥ 8.0</span>
                <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-[#2E75B6] inline-block" /> 7.0 – 7.9</span>
                <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-[#C62828] inline-block" /> &lt; 7.0</span>
              </div>
            )}
          </div>
          {!loading && rendimiento.length === 0 ? (
            <EmptyState icon={BarChart3} title="No existen calificaciones registradas para graficar." />
          ) : (
            <div role="img" aria-label={`Gráfico de barras del promedio de calificaciones por paralelo: ${rendimiento.map(d => `${d.paralelo} ${d.promedio}`).join(", ")}`}>
              <ResponsiveContainer width="100%" height={200}>
                <BarChart data={rendimiento} margin={{ top:0, right:0, left:-15, bottom:0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#F0F2F5" vertical={false} />
                  <XAxis dataKey="paralelo" tick={{ fontSize:12, fill:"#64748B" }} axisLine={false} tickLine={false} />
                  <YAxis domain={[0,10]} ticks={[0,2,4,6,7,8,10]} tick={{ fontSize:12, fill:"#64748B" }} axisLine={false} tickLine={false} />
                  <Tooltip content={<ChartTooltip />} cursor={{ fill:"#F5F7FA" }} />
                  <Bar dataKey="promedio" radius={[4,4,0,0]}>
                    {rendimiento.map((d, i) => <Cell key={i} fill={barColor(d.promedio)} />)}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>}

      </div>

      {moraAbierta && <MoraDrilldown onClose={() => setMoraAbierta(false)} />}
      {promedioAbierto && <PromedioDrilldown onClose={() => setPromedioAbierto(false)} />}
      {ausenciasAbiertas && <AusenciasDrilldown onClose={() => setAusenciasAbiertas(false)} rol={rol} />}
      {mensajesAbiertos && <MensajesDrilldown onClose={() => setMensajesAbiertos(false)} rol={rol} />}
    </div>
  );
}
