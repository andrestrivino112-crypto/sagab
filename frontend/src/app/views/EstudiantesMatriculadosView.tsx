import { useCallback, useState } from "react";
import {
  AlertCircle, CalendarDays, Download, Eye, FileText, GraduationCap,
  Loader2, Mail, Phone, RefreshCw, Search, UserRound, Users,
} from "lucide-react";
import { ApiError } from "../../api/client";
import { type OrigenMatricula, estudiantes as estudiantesApi, matriculas, type MatriculaResumen, type EstudianteMatriculado } from "../../api/sagab";
import { Btn } from "../components/Btn";
import { EmptyState } from "../components/EmptyState";
import { Modal } from "../components/Modal";
import { TopBar } from "../components/TopBar";
import { useToast } from "../components/Toast";

import { EditarMatricula } from "../../features/enrollments/EditarMatricula";
import { usePagina } from "../hooks/usePagina";
import { Paginacion } from "../components/Paginacion";

interface Grupo {
  clave: string;
  curso: string;
  paralelo: string;
  anioLectivo: string;
  estudiantes: MatriculaResumen[];
}

const texto = (valor: string | null | undefined) => valor?.trim() || "No registrado";
const nombreRepresentante = (estudiante: MatriculaResumen) =>
  [estudiante.representanteNombres, estudiante.representanteApellidos].filter(Boolean).join(" ") || "No registrado";
const fecha = (valor: string | null | undefined) => {
  if (!valor) return "No registrada";
  const normalizada = /^\d{4}-\d{2}-\d{2}$/.test(valor) ? `${valor}T12:00:00` : valor;
  const parsed = new Date(normalizada);
  return Number.isNaN(parsed.getTime()) ? valor : parsed.toLocaleDateString("es-EC", { day: "2-digit", month: "long", year: "numeric" });
};
const nombreArchivo = (valor: string) => valor.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-zA-Z0-9-]+/g, "-").replace(/^-|-$/g, "").toLowerCase();
const DOCUMENTO_LABEL: Record<string, string> = {
  cedula_est: "Copia de cédula del estudiante",
  partida: "Partida de nacimiento",
  foto: "Foto tamaño carnet",
  conducta: "Certificado de conducta",
};
const documentos = (lista: string[]) => lista.map(item => DOCUMENTO_LABEL[item] ?? item).join(", ");

const agrupar = (lista: MatriculaResumen[]): Grupo[] => {
  const grupos = new Map<string, Grupo>();
  for (const estudiante of lista) {
    const clave = `${estudiante.anioLectivo}|${estudiante.curso}|${estudiante.paralelo}`;
    const grupo = grupos.get(clave) ?? {
      clave, curso: estudiante.curso, paralelo: estudiante.paralelo,
      anioLectivo: estudiante.anioLectivo, estudiantes: [],
    };
    grupo.estudiantes.push(estudiante);
    grupos.set(clave, grupo);
  }
  return [...grupos.values()];
};

function Dato({ etiqueta, valor }: { etiqueta: string; valor: React.ReactNode }) {
  return <div className="rounded-lg border border-gray-100 bg-gray-50 px-3 py-2.5">
    <dt className="text-[10px] font-bold uppercase tracking-wide text-gray-500">{etiqueta}</dt>
    <dd className="mt-1 break-words text-sm font-medium text-gray-800">{valor}</dd>
  </div>;
}

function DetalleMatricula({ estudiante, onClose, onDescargar, descargando, onEditar, onRetirar }: {
  estudiante: EstudianteMatriculado;
  onClose: () => void;
  onDescargar: (estudiante: EstudianteMatriculado) => void;
  descargando: boolean; onEditar: () => void; onRetirar: () => void;
}) {
  return <Modal title="Datos completos de la matrícula" size="lg" onClose={onClose}>
    <div className="space-y-5">
      <div className="flex flex-col gap-3 rounded-xl bg-gradient-to-r from-[#17486E] to-[#2E75B6] p-4 text-white sm:flex-row sm:items-center sm:justify-between">
        <div className="flex min-w-0 items-center gap-3">
          <span className="flex h-11 w-11 flex-shrink-0 items-center justify-center rounded-xl bg-white/15"><UserRound size={22} /></span>
          <div className="min-w-0"><p className="truncate font-bold">{estudiante.nombreCompleto}</p><p className="mt-0.5 text-xs text-white/75">{estudiante.codigo} · {estudiante.curso} {estudiante.paralelo} · {estudiante.anioLectivo}</p></div>
        </div>
        <Btn type="button" size="sm" variant="secondary" disabled={descargando} onClick={() => onDescargar(estudiante)} className="flex-shrink-0">
          {descargando ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />}Descargar ficha PDF
        </Btn>
      </div>

      <section><h3 className="mb-2 flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#1F4E79]"><UserRound size={15} />Datos del estudiante</h3>
        <dl className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
          <Dato etiqueta="Cédula" valor={texto(estudiante.cedula)} /><Dato etiqueta="Fecha de nacimiento" valor={fecha(estudiante.fechaNacimiento)} /><Dato etiqueta="Género" valor={texto(estudiante.genero)} />
          <Dato etiqueta="Teléfono" valor={texto(estudiante.telefono)} /><Dato etiqueta="Tipo de sangre" valor={texto(estudiante.tipoSangre)} /><Dato etiqueta="Condición médica" valor={texto(estudiante.condicionMedica)} />
          <Dato etiqueta="Dirección domiciliaria" valor={texto(estudiante.direccion)} /><Dato etiqueta="Contacto de emergencia" valor={texto(estudiante.contactoEmergencia)} /><Dato etiqueta="Institución de procedencia" valor={texto(estudiante.institucionProcedencia)} />
        </dl>
      </section>

      <section><h3 className="mb-2 flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#1F4E79]"><GraduationCap size={15} />Información académica</h3>
        <dl className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
          <Dato etiqueta="Curso" valor={estudiante.curso} /><Dato etiqueta="Paralelo" valor={estudiante.paralelo} /><Dato etiqueta="Año lectivo" valor={estudiante.anioLectivo} />
          <Dato etiqueta="Fecha de matrícula" valor={fecha(estudiante.fechaMatricula)} /><Dato etiqueta="Código institucional" valor={estudiante.codigo} />
          <Dato etiqueta="Documentos entregados" valor={estudiante.documentosEntregados?.length ? documentos(estudiante.documentosEntregados) : "No registrados"} />
        </dl>
      </section>

      <section><h3 className="mb-2 flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#1F4E79]"><Users size={15} />Datos de contacto registrados</h3>
        <dl className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
          <Dato etiqueta="Representante" valor={nombreRepresentante(estudiante)} /><Dato etiqueta="Cédula" valor={texto(estudiante.representanteCedula)} /><Dato etiqueta="Parentesco" valor={texto(estudiante.parentesco)} />
          <Dato etiqueta="Correo electrónico" valor={texto(estudiante.representanteEmail)} /><Dato etiqueta="Teléfono" valor={texto(estudiante.representanteTelefono)} />
        </dl>
      </section>
      <div className="flex flex-wrap justify-end gap-2"><Btn type="button" variant="secondary" onClick={onEditar}>Editar ficha</Btn>
        <Btn type="button" variant="danger" onClick={onRetirar}>Retirar matrícula</Btn></div>
    </div>
  </Modal>;
}

export function EstudiantesMatriculadosView() {
  const toast = useToast();
  const [busqueda, setBusqueda] = useState("");
  const [pagina, setPagina] = useState(0);
  const buscar = useCallback((p: number) => matriculas.listar(busqueda, p), [busqueda]);
  const { datos, error, cargando: loading, actualizar: cargar } = usePagina(buscar, pagina, setPagina);
  const [descargando, setDescargando] = useState<number | null>(null);
  const [detalle, setDetalle] = useState<EstudianteMatriculado | null>(null);
  const [modo, setModo] = useState<"ver" | "editar" | "retirar">("ver");
  const [ocupado, setOcupado] = useState(false);
  const gruposVisibles = agrupar(datos?.contenido ?? []);

  const abrirFicha = async (id: number) => {
    setOcupado(true);
    try { setDetalle(await matriculas.ficha(id)); setModo("ver"); }
    catch (e) { toast.error(e instanceof ApiError ? e.message : "No se pudo abrir la ficha."); }
    finally { setOcupado(false); }
  };

  const retirar = async () => {
    if (!detalle) return;
    setOcupado(true);
    try {
      await matriculas.retirar(detalle.idEstudiante);
      setDetalle(null); cargar(); toast.success("Matrícula retirada");
    } catch (e) { toast.error(e instanceof ApiError ? e.message : "No se pudo retirar la matrícula."); }
    finally { setOcupado(false); }
  };

  const descargarFicha = async (estudiante: MatriculaResumen) => {
    setDescargando(estudiante.idEstudiante);
    try {
      const blob = await estudiantesApi.descargarFichaMatricula(estudiante.idEstudiante);
      const url = URL.createObjectURL(blob);
      const enlace = document.createElement("a");
      enlace.href = url;
      enlace.download = `matricula-${nombreArchivo(estudiante.nombreCompleto)}-${estudiante.codigo}.pdf`;
      document.body.appendChild(enlace);
      enlace.click();
      enlace.remove();
      URL.revokeObjectURL(url);
      toast.success("Ficha de matrícula descargada");
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : "No se pudo descargar la ficha de matrícula.");
    } finally {
      setDescargando(null);
    }
  };

  const totalVisible = gruposVisibles.reduce((total, grupo) => total + grupo.estudiantes.length, 0);

  return <div>
    <TopBar title="Estudiantes matriculados" subtitle="Consulta y descarga de fichas completas de matrícula" />
    <div className="space-y-5 p-4 sm:p-6 lg:p-8">
      <section className="overflow-hidden rounded-2xl bg-gradient-to-r from-[#17486E] via-[#1F5F91] to-[#2E75B6] p-4 text-white shadow-sm sm:p-5">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-3"><span className="flex h-11 w-11 items-center justify-center rounded-xl bg-white/15 ring-1 ring-white/20"><Users size={22} /></span><div><p className="text-2xl font-bold leading-none">{loading ? "…" : datos?.totalElementos ?? 0}</p><p className="mt-1 text-xs text-white/75">{busqueda ? "coincidencias en el periodo académico activo" : "estudiantes en el periodo académico activo"}</p></div></div>

        </div>
      </section>

      <section className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm sm:p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
          <label className="relative block min-w-0 flex-1"><span className="sr-only">Buscar estudiantes matriculados</span><Search size={17} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" /><input value={busqueda} maxLength={120} onChange={e => { setBusqueda(e.target.value); setPagina(0); }} placeholder="Buscar por estudiante, cédula, código, curso o representante" className="w-full rounded-xl border border-gray-300 bg-white py-2.5 pl-10 pr-3 text-sm focus:border-[#2E75B6] focus:outline-none focus:ring-2 focus:ring-[#2E75B6]/20" /></label>
          <Btn type="button" variant="secondary" onClick={cargar} disabled={loading}><RefreshCw size={15} className={loading ? "animate-spin" : ""} />Actualizar</Btn>
        </div>
        {!loading && <p aria-live="polite" className="mt-2 text-xs text-gray-500">Mostrando {totalVisible} de {datos?.totalElementos ?? 0} estudiante(s)</p>}
      </section>

      {error && <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-[#C62828]"><span className="flex items-start gap-2"><AlertCircle size={16} className="mt-0.5 flex-shrink-0" />{error}</span><Btn type="button" size="sm" variant="secondary" onClick={cargar}>Reintentar</Btn></div>}

      {loading ? <div role="status" className="rounded-xl border border-gray-200 bg-white py-20 text-center text-sm text-gray-500"><Loader2 size={18} className="mr-2 inline animate-spin" />Cargando estudiantes…</div>
        : !error && gruposVisibles.length === 0 ? <EmptyState icon={Users} title={!busqueda ? "No hay estudiantes matriculados" : "No hay coincidencias"} description={!busqueda ? "No existen estudiantes activos en el periodo académico vigente." : "Pruebe con otro nombre, cédula, código, curso o representante."} />
        : <div className="space-y-5">{gruposVisibles.map(grupo => <section key={grupo.clave} className="overflow-hidden rounded-xl border border-gray-200 bg-white shadow-sm">
          <header className="flex items-center justify-between gap-3 border-b border-blue-100 bg-[#F2F7FC] px-4 py-3 sm:px-5"><div className="flex min-w-0 items-center gap-3"><span className="flex h-9 w-9 flex-shrink-0 items-center justify-center rounded-lg bg-[#DCEBFA] text-[#1F5F91]"><GraduationCap size={18} /></span><div className="min-w-0"><h2 className="truncate font-semibold text-[#173F63]">{grupo.curso} · Paralelo {grupo.paralelo}</h2><p className="text-xs text-gray-500">{grupo.anioLectivo} · {grupo.estudiantes.length} en esta página</p></div></div></header>

          <div className="divide-y divide-gray-100 md:hidden">{grupo.estudiantes.map(estudiante => <article key={estudiante.idEstudiante} className="space-y-3 p-4">
            <div className="flex items-start justify-between gap-3"><div className="min-w-0"><p className="font-semibold text-gray-900">{estudiante.nombreCompleto}</p><p className="mt-0.5 text-xs font-medium text-[#2E75B6]">{estudiante.codigo}</p><Origen valor={estudiante.origen} /></div><span className="rounded-full bg-green-50 px-2 py-1 text-[10px] font-bold uppercase text-green-700">Matriculado</span></div>
            <div className="grid grid-cols-1 gap-1.5 text-xs text-gray-600"><p className="flex items-center gap-2"><FileText size={13} className="text-gray-400" />Cédula: {texto(estudiante.cedula)}</p><p className="flex items-center gap-2"><UserRound size={13} className="text-gray-400" />Contacto: {nombreRepresentante(estudiante)}</p><p className="flex items-center gap-2"><CalendarDays size={13} className="text-gray-400" />Matriculado: {fecha(estudiante.fechaMatricula)}</p></div>
            <div className="grid grid-cols-2 gap-2"><Btn type="button" size="sm" variant="secondary" disabled={ocupado} onClick={() => void abrirFicha(estudiante.idEstudiante)}><Eye size={14} />Ver datos</Btn><Btn type="button" size="sm" disabled={descargando === estudiante.idEstudiante} onClick={() => void descargarFicha(estudiante)}>{descargando === estudiante.idEstudiante ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />}Ficha PDF</Btn></div>
          </article>)}</div>

          <div className="hidden overflow-x-auto md:block"><table className="w-full min-w-[900px] text-left text-sm"><thead className="bg-gray-50 text-[10px] uppercase tracking-wider text-gray-500"><tr><th className="px-5 py-3">Estudiante</th><th className="px-4 py-3">Identificación</th><th className="px-4 py-3">Contacto registrado</th><th className="px-4 py-3">Fecha de matrícula</th><th className="px-5 py-3 text-right">Acciones</th></tr></thead><tbody className="divide-y divide-gray-100">{grupo.estudiantes.map(estudiante => <tr key={estudiante.idEstudiante} className="transition-colors hover:bg-[#F8FBFE]"><td className="px-5 py-3"><p className="font-semibold text-gray-900">{estudiante.nombreCompleto}</p><p className="mt-0.5 text-xs font-medium text-[#2E75B6]">{estudiante.codigo}</p><Origen valor={estudiante.origen} /></td><td className="px-4 py-3"><p className="text-gray-700">{texto(estudiante.cedula)}</p><p className="mt-0.5 text-xs text-gray-400">{texto(estudiante.genero)}</p></td><td className="px-4 py-3"><p className="max-w-[220px] truncate font-medium text-gray-700">{nombreRepresentante(estudiante)}</p><p className="mt-0.5 flex items-center gap-1 text-xs text-gray-400"><Mail size={11} />{texto(estudiante.representanteEmail)}</p><p className="mt-0.5 flex items-center gap-1 text-xs text-gray-400"><Phone size={11} />{texto(estudiante.representanteTelefono)}</p></td><td className="px-4 py-3 text-gray-600">{fecha(estudiante.fechaMatricula)}</td><td className="px-5 py-3"><div className="flex justify-end gap-2"><Btn type="button" size="sm" variant="ghost" disabled={ocupado} onClick={() => void abrirFicha(estudiante.idEstudiante)}><Eye size={14} />Ver datos</Btn><Btn type="button" size="sm" variant="secondary" disabled={descargando === estudiante.idEstudiante} onClick={() => void descargarFicha(estudiante)}>{descargando === estudiante.idEstudiante ? <Loader2 size={14} className="animate-spin" /> : <Download size={14} />}Ficha PDF</Btn></div></td></tr>)}</tbody></table></div>
        </section>)}</div>}
      {datos && <Paginacion pagina={pagina} totalPaginas={datos.totalPaginas} onChange={setPagina} />}
    </div>
    {detalle && modo === "ver" && <DetalleMatricula estudiante={detalle} onClose={() => setDetalle(null)}
      onDescargar={estudiante => void descargarFicha(estudiante)} descargando={descargando === detalle.idEstudiante}
      onEditar={() => setModo("editar")} onRetirar={() => setModo("retirar")} />}
    {detalle && modo === "editar" && <EditarMatricula estudiante={detalle} onClose={() => setModo("ver")}
      onGuardar={ficha => { setDetalle(ficha); setModo("ver"); cargar(); toast.success("Ficha actualizada"); }} />}
    {detalle && modo === "retirar" && <Modal title="Retirar matrícula" onClose={() => { if (!ocupado) setModo("ver"); }}>
      <p className="mb-4 text-sm">Se retirará a <strong>{detalle.nombreCompleto}</strong> de la nómina y se desactivará su acceso estudiantil. Su historial académico se conservará.</p>
      <div className="flex justify-end gap-2"><Btn type="button" variant="secondary" disabled={ocupado} onClick={() => setModo("ver")}>Cancelar</Btn>
        <Btn type="button" variant="danger" disabled={ocupado} onClick={() => void retirar()}>Confirmar retiro</Btn></div>
    </Modal>}
  </div>;
}

/** De dónde llegó el registro: formulario de SAGAB, archivo CSV o sistema externo por SOAP. */
function Origen({ valor }: { valor?: OrigenMatricula }) {
  if (!valor || valor === "SAGAB") return null;
  return <span className={`mt-1 inline-block rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide ${valor === "SOAP_EXTERNO" ? "bg-amber-100 text-amber-900" : "bg-slate-100 text-slate-700"}`}>
    {valor === "SOAP_EXTERNO" ? "Sistema externo (SOAP)" : "Importado CSV"}</span>;
}
