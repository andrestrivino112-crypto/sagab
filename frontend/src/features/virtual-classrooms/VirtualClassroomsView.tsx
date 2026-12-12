import { useCallback, useEffect, useState } from "react";
import { CalendarDays, ExternalLink, Loader2, Plus, RefreshCw, Video } from "lucide-react";
import { z } from "zod";
import { Campo, CONTROL, MensajeError } from "../../forms/Campo";
import { opcional, seleccion, texto } from "../../forms/reglas";
import { aplicarErroresApi, useFormulario } from "../../forms/useFormulario";
import type { RolSistema } from "../../api/auth";
import { ApiError } from "../../api/client";
import { asignaciones, type AsignacionOpcion } from "../../api/sagab";
import { Btn } from "../../app/components/Btn";
import { Modal } from "../../app/components/Modal";
import { aulasVirtuales, type ClaseVirtual, type AccesoVideo, type ProveedorVideo } from "./api";

const hoy = () => new Date().toLocaleDateString("en-CA");
const fechaEnUnMes = () => {
  const fecha = new Date();
  fecha.setDate(fecha.getDate() + 30);
  return fecha.toLocaleDateString("en-CA");
};
const horaLocal = (valor: string) => {
  const fecha = new Date(valor);
  return new Date(fecha.getTime() - fecha.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
};
const fechaClase = (valor: string) => new Intl.DateTimeFormat("es-EC", {
  dateStyle: "medium", timeStyle: "short", timeZone: "America/Guayaquil",
}).format(new Date(valor));
const mensajeError = (error: unknown) => error instanceof ApiError ? error.message : "No se pudo completar la operación. Intente nuevamente.";
const campo = "w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm focus:border-sky-600 focus:outline-none focus:ring-2 focus:ring-sky-100";

export function VirtualClassroomsView({ rol, idEstudiante, embed = false }: {
  rol: RolSistema; idEstudiante?: number; embed?: boolean;
}) {
  const gestiona = rol === "DOCENTE" || rol === "ADMIN" || rol === "SUPER_ADMIN";
  const [desde, setDesde] = useState(hoy);
  const [hasta, setHasta] = useState(fechaEnUnMes);
  const [clases, setClases] = useState<ClaseVirtual[]>([]);
  const [proveedor, setProveedor] = useState<ProveedorVideo | null>(null);
  const [opciones, setOpciones] = useState<AsignacionOpcion[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const [ciclo, setCiclo] = useState(0);
  const [editor, setEditor] = useState<ClaseVirtual | "nueva" | null>(null);
  const [cancelar, setCancelar] = useState<ClaseVirtual | null>(null);
  const [actividad, setActividad] = useState<ClaseVirtual | null>(null);
  const [acceso, setAcceso] = useState<AccesoVideo | null>(null);

  const actualizar = useCallback(() => setCiclo(n => n + 1), []);
  useEffect(() => {
    let vigente = true;
    setCargando(true);
    setError(null);
    setClases([]);
    setAcceso(null);
    void Promise.all([aulasVirtuales.listar(desde, hasta, idEstudiante), aulasVirtuales.proveedor()])
      .then(([lista, estado]) => { if (vigente) { setClases(lista); setProveedor(estado); } })
      .catch(e => { if (vigente) setError(mensajeError(e)); })
      .finally(() => { if (vigente) setCargando(false); });
    return () => { vigente = false; };
  }, [desde, hasta, idEstudiante, ciclo]);

  useEffect(() => {
    if (!gestiona) return;
    let vigente = true;
    void asignaciones.mias().then(lista => { if (vigente) setOpciones(lista); })
      .catch(e => { if (vigente) setError(mensajeError(e)); });
    return () => { vigente = false; };
  }, [gestiona]);

  const realizar = async (accion: () => Promise<unknown>, mensaje: string) => {
    setOcupado(true); setError(null); setAviso(null);
    try { await accion(); setAviso(mensaje); actualizar(); return true; }
    catch (e) { setError(mensajeError(e)); return false; }
    finally { setOcupado(false); }
  };

  const entrar = async (id: number) => {
    setOcupado(true); setError(null); setAcceso(null);
    try {
      const respuesta = await aulasVirtuales.acceso(id);
      const destino = new URL(respuesta.url);
      if (destino.protocol !== "https:" || destino.hostname !== "8x8.vc" || destino.username || destino.password) {
        throw new Error("Destino de videoconferencia no permitido");
      }
      setAcceso(respuesta);
    } catch (e) { setError(mensajeError(e)); }
    finally { setOcupado(false); }
  };

  return <section className={embed ? "space-y-5" : "mx-auto max-w-6xl space-y-5 p-4 sm:p-7"}>
    <header className="flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-gradient-to-r from-[#143A5A] to-[#23749B] p-6 text-white shadow-lg">
      <div><p className="text-xs font-semibold uppercase tracking-widest text-sky-100">SAGAB · Espacio de aprendizaje</p>
        <h1 className="mt-2 flex items-center gap-3 text-2xl font-bold"><Video aria-hidden="true" />Aulas virtuales</h1>
        <p className="mt-2 text-sm text-sky-100">Sesiones, materiales y actividades de tus materias.</p></div>
      {gestiona && <Btn type="button" variant="secondary" onClick={() => setEditor("nueva")} disabled={opciones.length === 0}>
        <Plus size={16} aria-hidden="true" />Programar clase</Btn>}
    </header>
    <div className="flex flex-wrap items-end gap-3 rounded-2xl border border-slate-200 bg-white p-4">
      <label className="min-w-36 flex-1 text-xs font-semibold text-slate-700">Desde<input className={`${campo} mt-1`} type="date" value={desde} onChange={e => setDesde(e.target.value)} /></label>
      <label className="min-w-36 flex-1 text-xs font-semibold text-slate-700">Hasta<input className={`${campo} mt-1`} type="date" value={hasta} min={desde} onChange={e => setHasta(e.target.value)} /></label>
      <Btn type="button" variant="secondary" onClick={actualizar} disabled={cargando}><RefreshCw size={15} aria-hidden="true" />Actualizar</Btn>
    </div>
    {proveedor && !proveedor.configurado && <p role="status" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950">
      {proveedor.mensaje || "La institución debe configurar el proveedor antes de habilitar las videollamadas."}</p>}
    {error && <p role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</p>}
    {aviso && <p role="status" className="rounded-xl bg-emerald-50 p-4 text-sm text-emerald-900">{aviso}</p>}
    {acceso && <div role="status" className="rounded-2xl border border-sky-200 bg-sky-50 p-5">
      <p className="font-semibold text-[#1F4E79]">Acceso preparado · {acceso.moderador ? "Moderador" : "Participante"}</p>
      <p className="mt-1 text-sm text-slate-600">Válido hasta {fechaClase(acceso.expiraEn)}. El ingreso solicitado se registra como evidencia de acceso.</p>
      <a className="mt-3 inline-flex items-center gap-2 rounded-xl bg-[#1F4E79] px-4 py-2 text-sm font-semibold text-white" href={acceso.url} target="_blank" rel="noopener noreferrer" referrerPolicy="no-referrer">
        Abrir videollamada<ExternalLink size={15} aria-hidden="true" /></a>
    </div>}
    {cargando ? <p role="status" className="flex items-center gap-2 p-8 text-slate-600"><Loader2 className="animate-spin" size={18} aria-hidden="true" />Cargando clases…</p>
      : clases.length === 0 && !error ? <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-10 text-center"><CalendarDays className="mx-auto mb-3 text-sky-700" size={32} aria-hidden="true" /><h2 className="font-semibold text-slate-800">Sin clases en estas fechas</h2><p className="mt-1 text-sm text-slate-500">Consulta otro rango o programa una sesión para tu asignación.</p></div>
      : <div className="grid gap-4 lg:grid-cols-2">{clases.map(clase => <article key={clase.idClase} className="flex flex-col rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="flex items-center justify-between gap-3"><span className="text-xs font-semibold uppercase tracking-wide text-sky-700">{clase.materia}</span><span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-700">{clase.estado.replace(/_/g, " ")}</span></div>
        <h2 className="mt-3 text-lg font-semibold text-[#143A5A]">{clase.titulo}</h2>
        <p className="mt-1 text-sm text-slate-600">{clase.docente} · {clase.paralelo}</p>
        <p className="mt-3 text-sm font-medium text-slate-800">{fechaClase(clase.inicio)} — {fechaClase(clase.fin)}</p>
        <p className="text-xs text-slate-500">Hora de Ecuador continental</p>
        {clase.descripcion && <p className="mt-3 whitespace-pre-wrap text-sm text-slate-600">{clase.descripcion}</p>}
        {clase.actividadPosterior && <div className="mt-4 rounded-xl bg-slate-50 p-3 text-sm"><p className="mb-1 font-semibold">Después de clase</p><p className="whitespace-pre-wrap">{clase.actividadPosterior}</p></div>}
        {gestiona && <p className="mt-3 text-xs text-slate-500">Solicitudes de acceso: {clase.ingresosSolicitados} · Recordatorio: {clase.recordatorioEstado}</p>}
        <div className="mt-5 flex flex-wrap gap-2 border-t border-slate-100 pt-4">
          {clase.estado !== "CANCELADA" && clase.estado !== "FINALIZADA" && rol !== "REPRESENTANTE" && <Btn type="button" onClick={() => void entrar(clase.idClase)} disabled={ocupado || !proveedor?.configurado}><Video size={15} aria-hidden="true" />Preparar acceso</Btn>}
          {gestiona && ["ERROR", "AGOTADO"].includes(clase.recordatorioEstado) && <Btn type="button" variant="secondary" disabled={ocupado} onClick={() => void realizar(() => aulasVirtuales.reintentarRecordatorios(clase.idClase), "Recordatorios preparados para reintentar.")}>Reintentar recordatorios</Btn>}
          {gestiona && clase.estado === "PROGRAMADA" && <><Btn type="button" variant="secondary" onClick={() => setEditor(clase)} disabled={ocupado}>Reprogramar</Btn><Btn type="button" variant="ghost" onClick={() => setCancelar(clase)} disabled={ocupado}>Cancelar clase</Btn></>}
          {gestiona && clase.estado !== "CANCELADA" && <Btn type="button" variant="ghost" onClick={() => setActividad(clase)}>Actividad posterior</Btn>}
          {rol !== "ADMIN" && <a className="inline-flex items-center rounded-lg px-3 py-2 text-sm font-medium text-[#1F4E79] underline" href={gestiona ? `/#/${rol === "SUPER_ADMIN" ? "grades" : "resources"}?asignacion=${clase.idAsignacion}` : "/#/materias"}>Materiales de la materia</a>}
        </div>
      </article>)}</div>}
    {editor && <EditorClase clase={editor === "nueva" ? null : editor} opciones={opciones} ocupado={ocupado}
      onClose={() => !ocupado && setEditor(null)} onSave={async datos => {
        let fallo: unknown = null;
        const ok = await realizar(() => aulasVirtuales.guardar(datos, editor === "nueva" ? undefined : editor.idClase)
          .catch((e: unknown) => { fallo = e; throw e; }), "Clase programada correctamente.");
        if (ok) setEditor(null);
        return fallo;
      }} />}
    {cancelar && <Modal title="Cancelar clase virtual" onClose={() => !ocupado && setCancelar(null)} size="sm"><p className="mb-5 text-sm text-slate-700">Se cancelará «{cancelar.titulo}» y se impedirá el acceso a la sesión.</p><div className="flex justify-end gap-2"><Btn type="button" variant="secondary" onClick={() => setCancelar(null)} disabled={ocupado}>Volver</Btn><Btn type="button" variant="danger" disabled={ocupado} onClick={() => void realizar(() => aulasVirtuales.cancelar(cancelar), "Clase cancelada.").then(ok => { if (ok) setCancelar(null); })}>Confirmar cancelación</Btn></div></Modal>}
    {actividad && <Modal title="Actividad posterior a la clase" onClose={() => !ocupado && setActividad(null)}>
      <ActividadForm inicial={actividad.actividadPosterior ?? ""} ocupado={ocupado}
        onSave={texto => void realizar(() => aulasVirtuales.actividad(actividad.idClase, texto), "Actividad guardada.").then(ok => { if (ok) setActividad(null); })} />
    </Modal>}
  </section>;
}

function ActividadForm({ inicial, ocupado, onSave }: { inicial: string; ocupado: boolean; onSave: (texto: string) => void }) {
  const form = useFormulario<{ actividad: string }>(z.object({ actividad: texto(3, 2000) }), { actividad: inicial });
  const { register, formState: { errors, isValid } } = form;
  return <form noValidate onSubmit={form.handleSubmit(v => onSave(v.actividad.trim()))}>
    <Campo label="Indicaciones" error={errors.actividad?.message}><textarea className={`${CONTROL} min-h-32`} maxLength={2000} {...register("actividad")} /></Campo>
    <div className="mt-4 flex justify-end"><Btn type="submit" disabled={ocupado || !isValid}>Guardar actividad</Btn></div>
  </form>;
}

// Mismas reglas que GuardarClaseRequest.
const esquemaClase = z.object({
  idAsignacion: seleccion, titulo: texto(3, 150), descripcion: opcional(2000),
  inicio: z.string().min(1, "Campo obligatorio"), fin: z.string().min(1, "Campo obligatorio"),
}).superRefine((v, ctx) => {
  if (v.inicio && v.fin && v.fin <= v.inicio) ctx.addIssue({ code: "custom", path: ["fin"], message: "El fin debe ser posterior al inicio" });
}, { when: () => true });

function EditorClase({ clase, opciones, ocupado, onClose, onSave }: {
  clase: ClaseVirtual | null; opciones: AsignacionOpcion[]; ocupado: boolean; onClose: () => void;
  onSave: (datos: import("./api").GuardarClase) => Promise<unknown>;
}) {
  const form = useFormulario<z.input<typeof esquemaClase>>(esquemaClase, {
    idAsignacion: String(clase?.idAsignacion ?? opciones[0]?.idAsignacion ?? ""),
    titulo: clase?.titulo ?? "", descripcion: clase?.descripcion ?? "",
    inicio: clase ? horaLocal(clase.inicio) : "", fin: clase ? horaLocal(clase.fin) : "",
  });
  const { register, formState: { errors, isValid } } = form;
  const enviar = form.handleSubmit(async v => {
    const fallo = await onSave({ idAsignacion: Number(v.idAsignacion), titulo: v.titulo.trim(), descripcion: v.descripcion.trim() || undefined, inicio: new Date(v.inicio).toISOString(), fin: new Date(v.fin).toISOString(), version: clase?.version });
    if (fallo) form.setError("root", { message: aplicarErroresApi(form, fallo) });
  });
  return <Modal title={clase ? "Reprogramar clase" : "Programar clase virtual"} onClose={onClose}><form className="space-y-4" onSubmit={enviar} noValidate>
    <Campo label="Asignación" error={errors.idAsignacion?.message}><select className={CONTROL} {...register("idAsignacion")}>{opciones.filter(a => !clase || a.idAsignacion === clase.idAsignacion).map(a => <option key={a.idAsignacion} value={a.idAsignacion}>{a.materia} · {a.nivel} {a.seccion}</option>)}</select></Campo>
    <Campo label="Título" error={errors.titulo?.message}><input className={CONTROL} maxLength={150} {...register("titulo")} /></Campo>
    <Campo label="Descripción" error={errors.descripcion?.message}><textarea className={CONTROL} maxLength={2000} {...register("descripcion")} /></Campo>
    <div className="grid gap-3 sm:grid-cols-2">
      <Campo label="Inicio" error={errors.inicio?.message}><input className={CONTROL} type="datetime-local" {...register("inicio", { deps: ["fin"] })} /></Campo>
      <Campo label="Fin" error={errors.fin?.message}><input className={CONTROL} type="datetime-local" {...register("fin")} /></Campo>
    </div>
    <p className="text-xs text-slate-500">Ingrese las horas locales de su dispositivo. La agenda muestra el horario de Ecuador continental.</p>
    <MensajeError>{errors.root?.message}</MensajeError>
    <div className="flex justify-end gap-2"><Btn type="button" variant="secondary" onClick={onClose} disabled={ocupado}>Volver</Btn><Btn type="submit" disabled={ocupado || !isValid}>{ocupado ? "Guardando…" : "Guardar clase"}</Btn></div>
  </form></Modal>;
}
