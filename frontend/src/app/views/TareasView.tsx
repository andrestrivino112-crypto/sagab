import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { AlertCircle, CheckCircle2, Clock, Download, FileUp, Loader2, Paperclip, Pencil, Plus, Send, Trash2 } from "lucide-react";
import { ApiError } from "../../api/client";
import {
  tareas as tareasApi,
  type AdjuntoTareaResponse, type TareaResponse, type EntregaResponse,
} from "../../api/sagab";
import { EmptyState } from "../components/EmptyState";
import { Btn } from "../components/Btn";
import { Badge } from "../components/Badge";
import { FileUpload } from "../components/FileUpload";
import { Modal } from "../components/Modal";
import { TopBar } from "../components/TopBar";
import { useToast } from "../components/Toast";
import { useAsignaciones } from "../hooks/useAsignaciones";
import { ClaseActivaDocente } from "../components/ClaseActivaDocente";
import { z } from "zod";
import type { UseFormReturn } from "react-hook-form";
import { Campo, CONTROL, MensajeError } from "../../forms/Campo";
import * as reglas from "../../forms/reglas";
import { aplicarErroresApi, useFormulario } from "../../forms/useFormulario";

const ESTADO_BADGE: Record<EntregaResponse["estado"], { v: "success" | "warning" | "error" | "info"; label: string }> = {
  PENDIENTE: { v: "info", label: "Pendiente" },
  ENTREGADO: { v: "warning", label: "Entregado" },
  REVISADO:  { v: "success", label: "Revisado" },
};

/** Convierte un ISO (OffsetDateTime del backend) al formato local que espera <input type="datetime-local">. */
function toDatetimeLocalValue(iso: string): string {
  const d = new Date(iso);
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

const esquemaTarea = z.object({
  titulo: reglas.texto(3, 150),
  descripcion: reglas.opcional(1000),
  fechaLimite: z.string().min(1, "Campo obligatorio")
    .refine(v => v === "" || new Date(v).getTime() > Date.now(), "La fecha límite debe ser futura"),
  parcial: z.string(),
  puntaje: reglas.numero(0.01, 100),
});
type TareaDatos = z.infer<typeof esquemaTarea>;
const TAREA_VACIA: TareaDatos = { titulo: "", descripcion: "", fechaLimite: "", parcial: "1", puntaje: "10" };

const esquemaAdjunto = z.object({
  nombre: reglas.texto(3, 150),
  archivo: z.custom<File | null>().refine(Boolean, "Seleccione un archivo"),
});

const esquemaRevision = z.object({
  nota: z.string().refine(v => v.trim() === "" || (reglas.aNumero(v) >= 1 && reglas.aNumero(v) <= 10),
    "La nota debe estar entre 1 y 10"),
  observacion: reglas.opcional(500),
});

/** Campos comunes para publicar y editar un deber. */
function CamposTarea({ form, fechaMinima }: { form: UseFormReturn<TareaDatos>; fechaMinima: string }) {
  const { register, formState: { errors } } = form;
  return (
    <>
      <Campo label="Título" error={errors.titulo?.message}>
        <input maxLength={150} placeholder="Ej. Ensayo sobre la Revolución Industrial" className={CONTROL} {...register("titulo")} />
      </Campo>
      <Campo label="Descripción (opcional)" error={errors.descripcion?.message}>
        <textarea maxLength={1000} rows={2} className={CONTROL} {...register("descripcion")} />
      </Campo>
      <div className="flex flex-col gap-3 sm:flex-row sm:flex-wrap">
        <Campo label="Fecha límite" error={errors.fechaLimite?.message} className="min-w-0 flex-1 sm:min-w-[200px] sm:max-w-xs">
          <input type="datetime-local" min={fechaMinima} className={CONTROL} {...register("fechaLimite")} />
        </Campo>
        <Campo label="Parcial" className="w-full sm:max-w-[140px]">
          <select className={CONTROL} {...register("parcial")}>
            <option value="1">1er parcial</option>
            <option value="2">2do parcial</option>
            <option value="3">3er parcial</option>
          </select>
        </Campo>
        <Campo label="Puntaje" error={errors.puntaje?.message} className="w-full sm:max-w-[130px]">
          <input inputMode="decimal" className={CONTROL} {...register("puntaje")} />
        </Campo>
      </div>
    </>
  );
}

export function TareasView({ soloLectura = false }: { soloLectura?: boolean }) {
  const toast = useToast();
  const {
    opciones: asignacionesOpciones, asignacion,
    error: errorAsignaciones, loading: loadingAsignaciones, recargar: recargarAsignaciones,
  } = useAsignaciones();
  const [tareas, setTareas] = useState<TareaResponse[]>([]);
  const [idTareaSel, setIdTareaSel] = useState<number | null>(null);
  const [entregas, setEntregas] = useState<EntregaResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [loadingEntregas, setLoadingEntregas] = useState(false);
  const [loadingAdjuntos, setLoadingAdjuntos] = useState(false);
  const [errorApi, setErrorApi] = useState<string | null>(null);
  const [errorEntregas, setErrorEntregas] = useState<string | null>(null);
  const [errorAdjuntos, setErrorAdjuntos] = useState<string | null>(null);
  const [confirmacion, setConfirmacion] = useState<string | null>(null);

  const [mostrarForm, setMostrarForm] = useState(false);
  const crearForm = useFormulario(esquemaTarea, TAREA_VACIA);
  const { reset: resetCrear } = crearForm;
  const [guardando, setGuardando] = useState(false);

  const [editando, setEditando] = useState<TareaResponse | null>(null);
  const editarForm = useFormulario(esquemaTarea, TAREA_VACIA, { mode: "all" });
  const { reset: resetEditar } = editarForm;
  const [guardandoEdicion, setGuardandoEdicion] = useState(false);

  const [eliminando, setEliminando] = useState<TareaResponse | null>(null);
  const [borrando, setBorrando] = useState(false);

  const [adjuntos, setAdjuntos] = useState<AdjuntoTareaResponse[]>([]);
  const adjuntoForm = useFormulario(esquemaAdjunto, { nombre: "", archivo: null });
  const { reset: resetAdjunto } = adjuntoForm;
  const [subiendoAdjunto, setSubiendoAdjunto] = useState(false);
  const [eliminandoAdjuntoId, setEliminandoAdjuntoId] = useState<number | null>(null);
  const [adjuntoUploadKey, setAdjuntoUploadKey] = useState(0);

  const [calificando, setCalificando] = useState<EntregaResponse | null>(null);
  const revisionForm = useFormulario(esquemaRevision, { nota: "", observacion: "" }, { mode: "all" });
  const { reset: resetRevision } = revisionForm;
  const [guardandoRevision, setGuardandoRevision] = useState(false);
  const solicitudTareas = useRef(0);
  const solicitudEntregas = useRef(0);
  const solicitudAdjuntos = useRef(0);
  const idAsignacion = asignacion?.idAsignacion;

  const invalidarTodasLasSolicitudes = useCallback(() => {
    solicitudTareas.current++;
    solicitudEntregas.current++;
    solicitudAdjuntos.current++;
  }, []);

  const invalidarSolicitudesDeDetalle = useCallback(() => {
    solicitudEntregas.current++;
    solicitudAdjuntos.current++;
  }, []);

  const limpiarCreacion = () => {
    resetCrear(TAREA_VACIA); setMostrarForm(false);
  };

  const cargarTareas = useCallback(async (idPreferida?: number) => {
    if (idAsignacion == null) return;
    const solicitud = ++solicitudTareas.current;
    setLoading(true);
    setErrorApi(null);
    try {
      const lista = (await tareasApi.porAsignacion(idAsignacion)).filter(tarea => !tarea.evaluacion);
      if (solicitud !== solicitudTareas.current) return;
      setTareas(lista);
      const seleccion = idPreferida != null && lista.some(t => t.idTarea === idPreferida)
        ? idPreferida : lista[0]?.idTarea ?? null;
      setIdTareaSel(seleccion);
    } catch (e) {
      if (solicitud !== solicitudTareas.current) return;
      setTareas([]);
      setIdTareaSel(null);
      setErrorApi(e instanceof ApiError ? e.message : "No se pudieron cargar los deberes.");
    } finally {
      if (solicitud === solicitudTareas.current) setLoading(false);
    }
  }, [idAsignacion]);

  const cargarEntregas = useCallback(async (idTarea: number) => {
    const solicitud = ++solicitudEntregas.current;
    setLoadingEntregas(true);
    setErrorEntregas(null);
    try {
      const lista = await tareasApi.entregasDeTarea(idTarea);
      if (solicitud === solicitudEntregas.current) setEntregas(lista);
    } catch (e) {
      if (solicitud !== solicitudEntregas.current) return;
      setEntregas([]);
      setErrorEntregas(e instanceof ApiError ? e.message : "No se pudieron cargar las entregas.");
    } finally {
      if (solicitud === solicitudEntregas.current) setLoadingEntregas(false);
    }
  }, []);

  const cargarAdjuntos = useCallback(async (idTarea: number) => {
    const solicitud = ++solicitudAdjuntos.current;
    setLoadingAdjuntos(true);
    setErrorAdjuntos(null);
    try {
      const lista = await tareasApi.adjuntosDeTarea(idTarea);
      if (solicitud === solicitudAdjuntos.current) setAdjuntos(lista);
    } catch (e) {
      if (solicitud !== solicitudAdjuntos.current) return;
      setAdjuntos([]);
      setErrorAdjuntos(e instanceof ApiError ? e.message : "No se pudo cargar el material de apoyo.");
    } finally {
      if (solicitud === solicitudAdjuntos.current) setLoadingAdjuntos(false);
    }
  }, []);

  useEffect(() => {
    invalidarTodasLasSolicitudes();
    setTareas([]); setIdTareaSel(null); setEntregas([]); setAdjuntos([]);
    setLoading(false); setLoadingEntregas(false); setLoadingAdjuntos(false);
    setErrorApi(null); setErrorEntregas(null); setErrorAdjuntos(null); setConfirmacion(null);
    setMostrarForm(false); resetCrear(TAREA_VACIA);
    setEditando(null); resetEditar(TAREA_VACIA);
    setEliminando(null); setCalificando(null); resetRevision();
    resetAdjunto(); setAdjuntoUploadKey(k => k + 1);
    if (idAsignacion != null) void cargarTareas();
    return invalidarTodasLasSolicitudes;
  }, [cargarTareas, idAsignacion, invalidarTodasLasSolicitudes, resetAdjunto, resetCrear, resetEditar, resetRevision]);

  useEffect(() => {
    invalidarSolicitudesDeDetalle();
    setEntregas([]); setAdjuntos([]);
    setLoadingEntregas(false); setLoadingAdjuntos(false);
    setErrorEntregas(null); setErrorAdjuntos(null);
    setEditando(null); resetEditar(TAREA_VACIA);
    setEliminando(null); setCalificando(null); resetRevision();
    resetAdjunto(); setAdjuntoUploadKey(k => k + 1);
    if (idTareaSel != null) {
      void cargarEntregas(idTareaSel);
      void cargarAdjuntos(idTareaSel);
    }
    return invalidarSolicitudesDeDetalle;
  }, [cargarAdjuntos, cargarEntregas, idTareaSel, invalidarSolicitudesDeDetalle, resetAdjunto, resetEditar, resetRevision]);

  const crearTarea = (evento?: React.BaseSyntheticEvent) => crearForm.handleSubmit(async datos => {
    if (!asignacion) return;
    setGuardando(true);
    try {
      const creada = await tareasApi.crear(asignacion.idAsignacion, datos.titulo.trim(), datos.descripcion.trim() || undefined,
        new Date(datos.fechaLimite).toISOString(), Number(datos.parcial) as 1 | 2 | 3, reglas.aNumero(datos.puntaje));
      toast.success("Deber publicado correctamente");
      setConfirmacion(`Deber “${creada.titulo}” publicado correctamente.`);
      limpiarCreacion();
      await cargarTareas(creada.idTarea);
    } catch (err) {
      toast.error(aplicarErroresApi(crearForm, err, {}, "No se pudo publicar el deber."));
    } finally {
      setGuardando(false);
    }
  })(evento);

  const abrirEditar = (t: TareaResponse) => {
    setEditando(t);
    resetEditar({
      titulo: t.titulo, descripcion: t.descripcion ?? "", fechaLimite: toDatetimeLocalValue(t.fechaLimite),
      parcial: String(t.parcial), puntaje: String(t.puntaje),
    });
  };

  const guardarEdicion = (evento?: React.BaseSyntheticEvent) => editarForm.handleSubmit(async datos => {
    if (!editando) return;
    setGuardandoEdicion(true);
    try {
      const actualizada = await tareasApi.editar(editando.idTarea, datos.titulo.trim(), datos.descripcion.trim() || undefined,
        new Date(datos.fechaLimite).toISOString(), Number(datos.parcial) as 1 | 2 | 3, reglas.aNumero(datos.puntaje));
      toast.success("Deber actualizado correctamente");
      setConfirmacion(`Deber “${actualizada.titulo}” actualizado correctamente.`);
      setEditando(null);
      await cargarTareas(actualizada.idTarea);
    } catch (err) {
      toast.error(aplicarErroresApi(editarForm, err, {}, "No se pudo actualizar el deber."));
    } finally {
      setGuardandoEdicion(false);
    }
  })(evento);

  const eliminarTarea = async () => {
    if (!eliminando) return;
    setBorrando(true);
    try {
      await tareasApi.eliminar(eliminando.idTarea);
      toast.success("Deber eliminado correctamente");
      const restantes = tareas.filter(t => t.idTarea !== eliminando.idTarea);
      setConfirmacion(`Deber “${eliminando.titulo}” eliminado correctamente.`);
      setEliminando(null);
      await cargarTareas(restantes[0]?.idTarea);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo eliminar el deber.");
    } finally {
      setBorrando(false);
    }
  };

  const subirAdjunto = (evento?: React.BaseSyntheticEvent) => adjuntoForm.handleSubmit(async ({ nombre, archivo }) => {
    if (idTareaSel == null || !archivo) return;
    setSubiendoAdjunto(true);
    try {
      await tareasApi.subirAdjunto(idTareaSel, nombre.trim(), archivo);
      toast.success("Material de apoyo publicado");
      setConfirmacion(`Material “${nombre.trim()}” publicado correctamente.`);
      resetAdjunto();
      setAdjuntoUploadKey(k => k + 1);
      await cargarAdjuntos(idTareaSel);
    } catch (err) {
      toast.error(aplicarErroresApi(adjuntoForm, err, {}, "No se pudo publicar el material de apoyo."));
    } finally {
      setSubiendoAdjunto(false);
    }
  })(evento);

  const descargarAdjunto = async (idAdjunto: number) => {
    try {
      const { url } = await tareasApi.urlDescargaAdjunto(idAdjunto);
      window.open(url, "_blank", "noopener,noreferrer");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo generar el enlace de descarga.");
    }
  };

  const eliminarAdjunto = async (idAdjunto: number) => {
    setEliminandoAdjuntoId(idAdjunto);
    try {
      await tareasApi.eliminarAdjunto(idAdjunto);
      setConfirmacion("Material de apoyo eliminado correctamente.");
      if (idTareaSel != null) await cargarAdjuntos(idTareaSel);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo eliminar el material.");
    } finally {
      setEliminandoAdjuntoId(null);
    }
  };

  const abrirCalificar = (en: EntregaResponse) => {
    setCalificando(en);
    resetRevision({ nota: en.nota != null ? String(en.nota) : "", observacion: en.observacionDocente ?? "" });
  };

  const guardarRevision = (evento?: React.BaseSyntheticEvent) => revisionForm.handleSubmit(async datos => {
    if (!calificando) return;
    setGuardandoRevision(true);
    try {
      await tareasApi.revisar(calificando.idEntrega, datos.observacion.trim() || undefined,
        datos.nota.trim() === "" ? undefined : reglas.aNumero(datos.nota));
      toast.success("Entrega calificada correctamente");
      setConfirmacion(`Entrega de ${calificando.estudiante} calificada correctamente.`);
      setCalificando(null);
      resetRevision();
      if (idTareaSel != null) await cargarEntregas(idTareaSel);
    } catch (err) {
      toast.error(aplicarErroresApi(revisionForm, err, {}, "No se pudo calificar la entrega."));
    } finally {
      setGuardandoRevision(false);
    }
  })(evento);

  const descargar = async (idEntrega: number) => {
    try {
      const { url } = await tareasApi.urlDescarga(idEntrega);
      window.open(url, "_blank", "noopener,noreferrer");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo generar el enlace de descarga.");
    }
  };

  const tareaSel = tareas.find(t => t.idTarea === idTareaSel);
  const fechaMinima = toDatetimeLocalValue(new Date().toISOString());
  const hayMutacion = guardando || guardandoEdicion || borrando || subiendoAdjunto
    || eliminandoAdjuntoId != null || guardandoRevision;
  const errorGeneral = errorAsignaciones ?? errorApi ?? errorEntregas;

  const reintentarGeneral = () => {
    if (errorAsignaciones) {
      void recargarAsignaciones();
    } else if (errorApi) {
      void cargarTareas(idTareaSel ?? undefined);
    } else if (errorEntregas && idTareaSel != null) {
      void cargarEntregas(idTareaSel);
    }
  };

  const resumenEntregas = useMemo(() => {
    const revisadas = entregas.filter(en => en.estado === "REVISADO").length;
    const porCalificar = entregas.filter(en => en.estado === "ENTREGADO").length;
    return { total: entregas.length, entregadas: revisadas + porCalificar, porCalificar };
  }, [entregas]);

  return (
    <div>
      <TopBar title="Deberes"
        subtitle={soloLectura ? "Consulte los deberes publicados y el estado de las entregas" : "Publique tareas y revise las entregas de sus estudiantes"} />
      <div className="p-4 sm:p-6">
        <ClaseActivaDocente asignacion={asignacion} loading={loadingAsignaciones}
          hayAsignaciones={asignacionesOpciones.length > 0} />
        {!soloLectura && (
          <div className="mb-4 flex justify-end">
            <Btn onClick={() => { if (mostrarForm) limpiarCreacion(); else setMostrarForm(true); }}
              disabled={!asignacion || loadingAsignaciones || hayMutacion} className="w-full sm:w-auto">
              <Plus size={14} aria-hidden="true" />Nuevo deber
            </Btn>
          </div>
        )}

        {errorGeneral && (
          <div role="alert" className="mb-4 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
            <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />
            <span className="flex-1">{errorGeneral}</span>
            <Btn type="button" size="sm" variant="secondary"
              disabled={loadingAsignaciones || loading || loadingEntregas} onClick={reintentarGeneral}>
              Reintentar
            </Btn>
          </div>
        )}

        {confirmacion && (
          <div role="status" className="mb-4 flex items-start gap-2 rounded-lg border border-green-200 bg-green-50 px-3 py-2.5 text-sm text-[#2E7D32]">
            <CheckCircle2 size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />{confirmacion}
          </div>
        )}

        {!soloLectura && mostrarForm && asignacion && (
          <form noValidate onSubmit={crearTarea} className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 mb-4 space-y-3">
            <CamposTarea form={crearForm} fechaMinima={fechaMinima} />
            <Btn disabled={guardando || !crearForm.formState.isValid}>
              {guardando ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Send size={14} aria-hidden="true" />}
              Publicar deber
            </Btn>
          </form>
        )}

        {!asignacion && !loadingAsignaciones && !loading && !errorAsignaciones && (
          <EmptyState icon={FileUp} title="Seleccione una asignación para ver o publicar deberes." />
        )}

        {asignacion && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
            <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 lg:col-span-1">
              <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest mb-3">Deberes publicados</p>
              {loading && <Loader2 size={16} className="animate-spin text-gray-400" aria-hidden="true" />}
              {!loading && !errorApi && tareas.length === 0 && <p className="text-sm text-gray-600">Todavía no hay deberes para esta asignación.</p>}
              <ul className="space-y-1">
                {tareas.map(t => (
                  <li key={t.idTarea}>
                    <button type="button" disabled={hayMutacion} onClick={() => setIdTareaSel(t.idTarea)}
                      className={`w-full text-left px-3 py-2 rounded-lg text-sm transition-colors
                        ${idTareaSel === t.idTarea ? "bg-[#EAF2FB] text-[#1F4E79] font-medium" : "hover:bg-gray-50 text-gray-700"}
                        disabled:opacity-50 disabled:cursor-not-allowed`}>
                      <p className="truncate">{t.titulo}</p>
                      <p className="text-[11px] text-gray-500 flex items-center gap-1 mt-0.5">
                        <Clock size={11} aria-hidden="true" />
                        Vence {new Date(t.fechaLimite).toLocaleString("es-EC", { day:"2-digit", month:"short", hour:"2-digit", minute:"2-digit" })}
                        {" · "}{t.puntaje} pts
                      </p>
                    </button>
                  </li>
                ))}
              </ul>
            </div>

            <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden lg:col-span-2">
              {!tareaSel ? (
                <div className="p-4"><EmptyState icon={FileUp} title="Seleccione un deber para ver las entregas." /></div>
              ) : (
                <div className="overflow-x-auto">
                  <div className="px-4 py-3 border-b border-gray-200 flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-[#1A1A1A] truncate">{tareaSel.titulo}</p>
                      <p className="text-xs text-gray-500 mt-0.5">
                        {resumenEntregas.entregadas}/{resumenEntregas.total} entregados
                        {resumenEntregas.porCalificar > 0 && ` · ${resumenEntregas.porCalificar} por calificar`}
                      </p>
                    </div>
                    {!soloLectura && (
                      <div className="flex items-center gap-1 flex-shrink-0">
                        <button type="button" title="Editar deber" disabled={hayMutacion || loadingEntregas}
                          onClick={() => abrirEditar(tareaSel)}
                          className="p-1.5 rounded-md text-gray-500 hover:bg-[#EAF2FB] hover:text-[#1F4E79] focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40 disabled:opacity-50 disabled:cursor-not-allowed">
                          <Pencil size={14} aria-hidden="true" />
                        </button>
                        <button type="button" title="Eliminar deber" disabled={hayMutacion || loadingEntregas}
                          onClick={() => setEliminando(tareaSel)}
                          className="p-1.5 rounded-md text-gray-500 hover:bg-red-50 hover:text-[#C62828] focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40 disabled:opacity-50 disabled:cursor-not-allowed">
                          <Trash2 size={14} aria-hidden="true" />
                        </button>
                      </div>
                    )}
                  </div>
                  {loadingEntregas ? (
                    <div className="px-4 py-8 text-center text-sm text-gray-600">
                      <Loader2 size={16} className="animate-spin inline-block mr-2" aria-hidden="true" />Cargando entregas…
                    </div>
                  ) : (
                  <table className="w-full text-sm">
                    <caption className="sr-only">Entregas de {tareaSel.titulo}</caption>
                    <thead>
                      <tr className="bg-[#F5F7FA] border-b border-gray-200">
                        <th scope="col" className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide">Estudiante</th>
                        <th scope="col" className="text-center px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide">Estado</th>
                        <th scope="col" className="text-center px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide">Acción</th>
                      </tr>
                    </thead>
                    <tbody>
                      {entregas.map((en, idx) => (
                        <tr key={en.idEntrega} className={`border-b border-gray-100 ${idx % 2 === 0 ? "bg-white" : "bg-[#FAFBFC]"}`}>
                          <td className="px-4 py-3 font-medium text-[#1A1A1A]">{en.estudiante}</td>
                          <td className="px-4 py-3 text-center">
                            <Badge v={ESTADO_BADGE[en.estado].v}>{ESTADO_BADGE[en.estado].label}</Badge>
                          </td>
                          <td className="px-4 py-3 text-center">
                            <div className="flex items-center justify-center gap-2">
                              {en.archivoNombreOriginal && (
                                <button type="button" onClick={() => descargar(en.idEntrega)}
                                  className="inline-flex items-center gap-1 text-xs font-medium text-[#2E75B6] hover:underline focus:outline-none">
                                  <Download size={12} aria-hidden="true" />Ver archivo
                                </button>
                              )}
                              {!soloLectura && en.estado === "ENTREGADO" && (
                                <button type="button" disabled={hayMutacion} onClick={() => abrirCalificar(en)}
                                  className="inline-flex items-center gap-1 text-xs font-medium text-[#2E7D32] hover:underline focus:outline-none disabled:opacity-50">
                                  <CheckCircle2 size={12} aria-hidden="true" />Calificar
                                </button>
                              )}
                              {!soloLectura && en.estado === "REVISADO" && (
                                <span className="text-[11px] font-medium text-[#1F4E79]">
                                  Cambios desde Académico
                                </span>
                              )}
                              {en.estado === "REVISADO" && (
                                <span className="text-xs text-gray-600">{en.nota != null ? `Nota: ${en.nota}` : "Sin nota"}</span>
                              )}
                              {en.estado === "PENDIENTE" && <span className="text-xs text-gray-400">Sin entregar</span>}
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                  )}
                </div>
              )}
            </div>
          </div>
        )}

        {asignacion && tareaSel && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 mt-4">
            <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest mb-3">Material de apoyo — {tareaSel.titulo}</p>
            {!soloLectura && (
              <form noValidate onSubmit={subirAdjunto} className="flex flex-wrap items-end gap-3 mb-4">
                <Campo label="Nombre" error={adjuntoForm.formState.errors.nombre?.message} className="flex-1 min-w-[200px]">
                  <input maxLength={150} placeholder="Ej. Guía de referencia" className={CONTROL} {...adjuntoForm.register("nombre")} />
                </Campo>
                <div className="min-w-[240px]">
                  <FileUpload key={adjuntoUploadKey}
                    accept=".pdf,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.zip,.rar,.jpg,.jpeg,.png,.webp,.gif,.mp4,.mp3" maxSizeMb={15}
                    onFileSelected={f => adjuntoForm.setValue("archivo", f, { shouldValidate: true, shouldDirty: true })}
                    disabled={subiendoAdjunto} label="Adjuntar archivo" />
                  <MensajeError>{adjuntoForm.formState.errors.archivo?.message}</MensajeError>
                </div>
                <Btn disabled={subiendoAdjunto || !adjuntoForm.formState.isValid}>
                  {subiendoAdjunto ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Paperclip size={14} aria-hidden="true" />}
                  Publicar
                </Btn>
              </form>
            )}
            {errorAdjuntos && (
              <div role="alert" className="mb-3 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
                <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />
                <span className="flex-1">{errorAdjuntos}</span>
                <Btn type="button" size="sm" variant="secondary" disabled={loadingAdjuntos}
                  onClick={() => { if (idTareaSel != null) void cargarAdjuntos(idTareaSel); }}>
                  Reintentar
                </Btn>
              </div>
            )}
            {loadingAdjuntos ? (
              <p className="text-sm text-gray-600"><Loader2 size={14} className="animate-spin inline-block mr-2" aria-hidden="true" />Cargando material…</p>
            ) : !errorAdjuntos && adjuntos.length === 0 ? (
              <p className="text-sm text-gray-500">No hay material de apoyo publicado para este deber.</p>
            ) : !errorAdjuntos ? (
              <ul className="divide-y divide-gray-100">
                {adjuntos.map(a => (
                  <li key={a.idAdjunto} className="py-2 flex items-center justify-between gap-3">
                    <button type="button" onClick={() => descargarAdjunto(a.idAdjunto)}
                      className="min-w-0 text-left flex items-center gap-1.5 text-sm text-[#2E75B6] hover:underline focus:outline-none">
                      <Paperclip size={13} className="flex-shrink-0" aria-hidden="true" /><span className="truncate">{a.nombre}</span>
                    </button>
                    {!soloLectura && (
                      <button type="button" disabled={eliminandoAdjuntoId === a.idAdjunto} onClick={() => eliminarAdjunto(a.idAdjunto)}
                        className="flex-shrink-0 p-1 rounded-md text-gray-400 hover:bg-red-50 hover:text-[#C62828] focus:outline-none disabled:opacity-50">
                        {eliminandoAdjuntoId === a.idAdjunto ? <Loader2 size={13} className="animate-spin" aria-hidden="true" /> : <Trash2 size={13} aria-hidden="true" />}
                      </button>
                    )}
                  </li>
                ))}
              </ul>
            ) : null}
          </div>
        )}
      </div>

      {editando && (
        <Modal title={`Editar deber — ${editando.titulo}`} onClose={() => setEditando(null)} size="md">
          <form noValidate onSubmit={guardarEdicion} className="space-y-3">
            <CamposTarea form={editarForm} fechaMinima={fechaMinima} />
            <div className="flex items-center justify-end gap-2 pt-1">
              <Btn type="button" variant="secondary" onClick={() => setEditando(null)}>Cancelar</Btn>
              <Btn disabled={guardandoEdicion || !editarForm.formState.isValid}>
                {guardandoEdicion ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <CheckCircle2 size={14} aria-hidden="true" />}
                Guardar cambios
              </Btn>
            </div>
          </form>
        </Modal>
      )}

      {eliminando && (
        <Modal title="Eliminar deber" onClose={() => setEliminando(null)} size="sm">
          <div className="space-y-4">
            <p className="text-sm text-gray-700">
              ¿Eliminar <strong>{eliminando.titulo}</strong>? Esta acción no se puede deshacer.
            </p>
            <div className="flex items-center justify-end gap-2">
              <Btn type="button" variant="secondary" onClick={() => setEliminando(null)}>Cancelar</Btn>
              <Btn type="button" variant="danger" onClick={eliminarTarea} disabled={borrando}>
                {borrando ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Trash2 size={14} aria-hidden="true" />}
                Eliminar
              </Btn>
            </div>
          </div>
        </Modal>
      )}

      {calificando && (
        <Modal title={`Calificar entrega — ${calificando.estudiante}`} onClose={() => setCalificando(null)} size="sm">
          <form noValidate onSubmit={guardarRevision} className="space-y-3">
            <Campo label="Nota (1.0 – 10.0, opcional)" error={revisionForm.formState.errors.nota?.message}>
              <input inputMode="decimal" className={CONTROL} {...revisionForm.register("nota")} />
            </Campo>
            <Campo label="Observación (opcional)" error={revisionForm.formState.errors.observacion?.message}>
              <textarea maxLength={500} rows={3} className={CONTROL} {...revisionForm.register("observacion")} />
            </Campo>
            <div className="flex items-center justify-end gap-2 pt-1">
              <Btn type="button" variant="secondary" onClick={() => setCalificando(null)}>Cancelar</Btn>
              <Btn disabled={guardandoRevision || !revisionForm.formState.isValid}>
                {guardandoRevision ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <CheckCircle2 size={14} aria-hidden="true" />}
                Guardar calificación
              </Btn>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
