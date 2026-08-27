import { useCallback, useEffect, useMemo, useState } from "react";
import { AlertCircle, BookOpen, CheckCircle2, ChevronDown, Layers3, Loader2, Pencil, Search, Trash2, UserPlus, Users, X } from "lucide-react";
import { ApiError } from "../../api/client";
import {
  asignaciones as asignacionesApi, personal as personalApi, type AsignacionCatalogos,
  type AsignacionOpcion, type PersonalResponse, type PersonalResumen, type RolPersonal,
} from "../../api/sagab";
import { Badge, type BadgeVariant } from "../components/Badge";
import { Btn } from "../components/Btn";
import { EmptyState } from "../components/EmptyState";
import { TopBar } from "../components/TopBar";
import { useToast } from "../components/Toast";

const ROLES: { v: RolPersonal; l: string }[] = [
  { v: "ADMIN", l: "Secretaría" },
  { v: "DOCENTE", l: "Docente" },
];

const ROL_BADGE: Record<string, BadgeVariant> = { ADMIN: "success", DOCENTE: "info" };
const ROL_LABEL: Record<string, string> = { ADMIN: "Secretaría", DOCENTE: "Docente" };

const VACIO = { nombres: "", apellidos: "", cedula: "", email: "", telefono: "", rol: "DOCENTE" as RolPersonal, tituloDocente: "" };

const mensajeError = (valor: unknown, respaldo: string) =>
  valor instanceof ApiError ? valor.message : respaldo;

const DOCENTES_POR_PAGINA = 6;

const iniciales = (nombre: string) => nombre.trim().split(/\s+/).slice(0, 2)
  .map(parte => parte.charAt(0).toUpperCase()).join("") || "D";

export function PersonalView() {
  const toast = useToast();
  const [form, setForm] = useState(VACIO);
  const [guardando, setGuardando] = useState(false);
  const [creado, setCreado] = useState<PersonalResponse | null>(null);

  const [lista, setLista] = useState<PersonalResumen[]>([]);
  const [loading, setLoading] = useState(false);
  const [errorApi, setErrorApi] = useState<string | null>(null);
  const [catalogRevision, setCatalogRevision] = useState(0);

  const cargar = useCallback(() => {
    setLoading(true);
    setErrorApi(null);
    personalApi.listar()
      .then(setLista)
      .catch(e => setErrorApi(e instanceof ApiError ? e.message : "No se pudo cargar el personal registrado."))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => { cargar(); }, [cargar]);

  const set = <K extends keyof typeof VACIO>(campo: K, valor: (typeof VACIO)[K]) =>
    setForm(p => ({ ...p, [campo]: valor }));

  const crear = async (e: React.FormEvent) => {
    e.preventDefault();
    setGuardando(true);
    setCreado(null);
    try {
      const resp = await personalApi.crear({
        nombres: form.nombres.trim(),
        apellidos: form.apellidos.trim(),
        cedula: form.cedula,
        email: form.email.trim(),
        telefono: form.telefono.trim() || undefined,
        rol: form.rol,
        tituloDocente: form.rol === "DOCENTE" ? (form.tituloDocente.trim() || undefined) : undefined,
      });
      setCreado(resp);
      toast.success("Cuenta creada correctamente");
      setForm(VACIO);
      cargar();
      if (resp.rol === "DOCENTE") setCatalogRevision(revision => revision + 1);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo crear la cuenta.");
    } finally {
      setGuardando(false);
    }
  };

  return (
    <div>
      <TopBar title="Personal" subtitle="Administrar cuentas de Secretaría, docentes y sus asignaciones académicas" />
      <div className="grid grid-cols-1 gap-4 p-4 sm:p-6 lg:grid-cols-2">
        <div>
          <form onSubmit={crear} className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 space-y-3">
            <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest">Nueva cuenta</p>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div>
                <label htmlFor="p-nombres" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Nombres</label>
                <input id="p-nombres" value={form.nombres} onChange={e => set("nombres", e.target.value)} required minLength={3} maxLength={80}
                  placeholder="Ej. Paola Andrea"
                  className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
              </div>
              <div>
                <label htmlFor="p-apellidos" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Apellidos</label>
                <input id="p-apellidos" value={form.apellidos} onChange={e => set("apellidos", e.target.value)} required minLength={3} maxLength={80}
                  placeholder="Ej. Vintimilla Ruiz"
                  className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
              </div>
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div>
                <label htmlFor="p-cedula" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Cédula</label>
                <input id="p-cedula" value={form.cedula} onChange={e => set("cedula", e.target.value.replace(/\D/g, "").slice(0, 10))}
                  required inputMode="numeric" maxLength={10} placeholder="1712345678"
                  className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
              </div>
              <div>
                <label htmlFor="p-telefono" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Teléfono (opcional)</label>
                <input id="p-telefono" value={form.telefono} onChange={e => set("telefono", e.target.value.replace(/\D/g, "").slice(0, 10))}
                  inputMode="numeric" maxLength={10} placeholder="0991234567"
                  className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
              </div>
            </div>

            <div>
              <label htmlFor="p-email" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Correo institucional</label>
              <input id="p-email" type="email" value={form.email} onChange={e => set("email", e.target.value)} required maxLength={120}
                placeholder="nombre@institucion.edu.ec"
                className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
            </div>

            <div>
              <label htmlFor="p-rol" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Rol</label>
              <select id="p-rol" value={form.rol} onChange={e => set("rol", e.target.value as RolPersonal)}
                className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6] bg-white">
                {ROLES.map(r => <option key={r.v} value={r.v}>{r.l}</option>)}
              </select>
            </div>

            {form.rol === "DOCENTE" && (
              <div>
                <label htmlFor="p-titulo" className="block text-[10px] font-semibold text-gray-600 uppercase tracking-widest mb-1">Título (opcional)</label>
                <input id="p-titulo" value={form.tituloDocente} onChange={e => set("tituloDocente", e.target.value)} maxLength={80}
                  placeholder="Ej. Lcda. en Educación"
                  className="w-full px-3 py-2 rounded-lg border border-gray-300 text-sm outline-none focus:ring-2 focus:ring-[#2E75B6]/30 focus:border-[#2E75B6]" />
              </div>
            )}

            <Btn disabled={guardando}>
              {guardando ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <UserPlus size={14} aria-hidden="true" />}
              Crear cuenta
            </Btn>
          </form>

          {creado && (
            <div role="status" className="mt-4 flex items-start gap-2 rounded-lg border border-green-200 bg-green-50 px-3 py-3 text-sm text-[#2E7D32]">
              <CheckCircle2 size={16} className="mt-0.5 flex-shrink-0" aria-hidden="true" />
              <div>
                <p className="font-semibold mb-1">Cuenta creada — {creado.nombreCompleto} ({ROL_LABEL[creado.rol] ?? creado.rol})</p>
                <p>Usuario: <strong>{creado.username}</strong></p>
                <p className="text-xs text-[#2E7D32]/80 mt-1">
                  La cuenta quedó pendiente de activación. Se generó un enlace seguro de un solo uso y se está enviando a {creado.email}.
                </p>
              </div>
            </div>
          )}
        </div>

        <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden h-fit">
          <p className="text-xs font-semibold text-gray-600 uppercase tracking-widest px-4 pt-4 pb-2">Personal registrado</p>
          {errorApi && (
            <div role="alert" className="mx-4 mb-3 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
              <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />{errorApi}
            </div>
          )}
          {loading && <div className="px-4 pb-4 text-sm text-gray-600"><Loader2 size={16} className="animate-spin inline-block mr-2" aria-hidden="true" />Cargando…</div>}
          {!loading && lista.length === 0 && !errorApi && (
            <div className="px-4 pb-4"><EmptyState icon={Users} title="Todavía no hay cuentas de Secretaría o docentes." /></div>
          )}
          {!loading && lista.length > 0 && (
            <ul className="divide-y divide-gray-100">
              {lista.map(p => (
                <li key={p.idUsuario} className="px-4 py-3 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-sm font-medium text-[#1A1A1A] truncate">{p.nombreCompleto}</p>
                    <p className="text-[11px] text-gray-500 truncate">{p.username} · {p.email}</p>
                  </div>
                  <div className="flex items-center gap-2 flex-shrink-0">
                    <Badge v={ROL_BADGE[p.rol] ?? "info"}>{ROL_LABEL[p.rol] ?? p.rol}</Badge>
                    {p.estado !== "ACTIVO" && <Badge v="error">{p.estado}</Badge>}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
      <div className="px-4 pb-8 sm:px-6"><AsignacionesPanel catalogRevision={catalogRevision} /></div>
    </div>
  );
}

const ASIGNACION_VACIA = { idDocente: "" as number | "", idsMaterias: [] as number[], idParalelo: "" as number | "", idPeriodo: "" as number | "" };

const etiquetaPeriodo = (periodo: AsignacionCatalogos["periodos"][number]) =>
  periodo.nombre.includes(periodo.anioLectivo) ? periodo.nombre : `${periodo.nombre} · ${periodo.anioLectivo}`;

const etiquetaParalelo = (paralelo: AsignacionCatalogos["paralelos"][number]) =>
  `${paralelo.nivel} · ${paralelo.anioLectivo} · ${paralelo.seccion}`;

function AsignacionesPanel({ catalogRevision }: { catalogRevision: number }) {
  const toast = useToast();
  const [catalogos, setCatalogos] = useState<AsignacionCatalogos | null>(null);
  const [lista, setLista] = useState<AsignacionOpcion[]>([]);
  const [form, setForm] = useState(ASIGNACION_VACIA);
  const [editing, setEditing] = useState<AsignacionOpcion | null>(null);
  const [query, setQuery] = useState("");
  const [filtroDocente, setFiltroDocente] = useState("");
  const [filtroPeriodo, setFiltroPeriodo] = useState("");
  const [paginaDocentes, setPaginaDocentes] = useState(0);
  const [docentesAbiertos, setDocentesAbiertos] = useState<Set<number>>(() => new Set());
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const cargar = useCallback(async () => {
    setLoading(true); setError(null);
    const [catalogosResult, asignacionesResult] = await Promise.allSettled([
      asignacionesApi.catalogos(), asignacionesApi.mias(),
    ]);

    const errores: string[] = [];
    if (catalogosResult.status === "fulfilled") {
      const c = catalogosResult.value;
      setCatalogos(c);
      const activo = c.periodos.find(p => p.activo) ?? c.periodos[0];
      setForm(prev => {
        const periodoActual = c.periodos.find(p => p.idPeriodo === prev.idPeriodo);
        const idPeriodo = periodoActual?.idPeriodo ?? activo?.idPeriodo ?? "";
        const anioLectivo = c.periodos.find(p => p.idPeriodo === idPeriodo)?.anioLectivo;
        const conservaParalelo = prev.idParalelo !== "" && c.paralelos.some(p =>
          p.idParalelo === prev.idParalelo && (!anioLectivo || p.anioLectivo === anioLectivo));
        return { ...prev, idPeriodo, idParalelo: conservaParalelo ? prev.idParalelo : "" };
      });
    } else {
      setCatalogos(null);
      errores.push(`Catálogos: ${mensajeError(catalogosResult.reason, "no se pudieron cargar docentes, materias, cursos y períodos")}`);
    }

    if (asignacionesResult.status === "fulfilled") {
      setLista(asignacionesResult.value);
    } else {
      errores.push(`Listado: ${mensajeError(asignacionesResult.reason, "no se pudieron cargar las asignaciones existentes")}`);
    }
    setError(errores.length > 0 ? errores.join(" · ") : null);
    setLoading(false);
  }, []);
  useEffect(() => { void cargar(); }, [cargar, catalogRevision]);

  const periodo = catalogos?.periodos.find(p => p.idPeriodo === form.idPeriodo);
  const paralelos = catalogos?.paralelos.filter(p => !periodo || p.anioLectivo === periodo.anioLectivo) ?? [];
  const catalogosVacios = catalogos ? [
    catalogos.docentes.length === 0 ? "docentes activos" : null,
    catalogos.periodos.length === 0 ? "períodos académicos" : null,
    catalogos.paralelos.length === 0 ? "cursos y paralelos" : null,
    catalogos.materias.length === 0 ? "materias" : null,
  ].filter((item): item is string => item !== null) : [];
  const formularioCompleto = catalogos !== null
    && form.idDocente !== ""
    && catalogos.docentes.some(d => d.idDocente === form.idDocente)
    && form.idPeriodo !== ""
    && catalogos.periodos.some(p => p.idPeriodo === form.idPeriodo)
    && form.idParalelo !== ""
    && paralelos.some(p => p.idParalelo === form.idParalelo)
    && form.idsMaterias.length > 0
    && form.idsMaterias.every(id => catalogos.materias.some(m => m.idMateria === id));
  const filtered = useMemo(() => lista.filter(a => {
    const text = `${a.docente} ${a.materia} ${a.paralelo} ${a.periodo}`.toLowerCase();
    return text.includes(query.trim().toLowerCase())
      && (!filtroDocente || a.idDocente === Number(filtroDocente))
      && (!filtroPeriodo || a.idPeriodo === Number(filtroPeriodo));
  }), [filtroDocente, filtroPeriodo, lista, query]);
  const gruposDocentes = useMemo(() => {
    const grupos = new Map<number, {
      idDocente: number;
      docente: string;
      asignaciones: AsignacionOpcion[];
      idsMateria: Set<number>;
    }>();
    for (const asignacion of filtered) {
      const grupo = grupos.get(asignacion.idDocente) ?? {
        idDocente: asignacion.idDocente,
        docente: asignacion.docente,
        asignaciones: [],
        idsMateria: new Set<number>(),
      };
      grupo.asignaciones.push(asignacion);
      grupo.idsMateria.add(asignacion.idMateria);
      grupos.set(asignacion.idDocente, grupo);
    }
    return [...grupos.values()]
      .map(grupo => ({ ...grupo, materiasUnicas: grupo.idsMateria.size }))
      .sort((a, b) => a.docente.localeCompare(b.docente, "es"));
  }, [filtered]);
  const totalPaginasDocentes = Math.max(1, Math.ceil(gruposDocentes.length / DOCENTES_POR_PAGINA));
  const paginaDocentesSegura = Math.min(paginaDocentes, totalPaginasDocentes - 1);
  const gruposVisibles = gruposDocentes.slice(
    paginaDocentesSegura * DOCENTES_POR_PAGINA,
    (paginaDocentesSegura + 1) * DOCENTES_POR_PAGINA,
  );

  useEffect(() => { setPaginaDocentes(0); }, [filtroDocente, filtroPeriodo, query]);

  const toggleDocente = (idDocente: number) => setDocentesAbiertos(actuales => {
    const siguientes = new Set(actuales);
    if (siguientes.has(idDocente)) siguientes.delete(idDocente);
    else siguientes.add(idDocente);
    return siguientes;
  });

  const reset = () => {
    const activo = catalogos?.periodos.find(p => p.activo) ?? catalogos?.periodos[0];
    setEditing(null); setForm({ ...ASIGNACION_VACIA, idPeriodo: activo?.idPeriodo ?? "" });
  };
  const toggleMateria = (id: number) => setForm(p => ({ ...p, idsMaterias: p.idsMaterias.includes(id) ? p.idsMaterias.filter(x => x !== id) : [...p.idsMaterias, id] }));
  const guardar = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!formularioCompleto) {
      setError("Seleccione un docente, un período, un curso y al menos una materia válida.");
      return;
    }
    setSaving(true); setError(null);
    try {
      if (editing) {
        await asignacionesApi.editar(editing.idAsignacion, {
          idDocente: Number(form.idDocente), idMateria: form.idsMaterias[0],
          idParalelo: Number(form.idParalelo), idPeriodo: Number(form.idPeriodo),
        });
        toast.success("Asignación actualizada");
      } else {
        await asignacionesApi.crear({
          idDocente: Number(form.idDocente), idsMaterias: form.idsMaterias,
          idParalelo: Number(form.idParalelo), idPeriodo: Number(form.idPeriodo),
        });
        toast.success(`${form.idsMaterias.length} asignación(es) creada(s)`);
      }
      reset(); setLista(await asignacionesApi.mias());
    } catch (e) {
      const detalle = mensajeError(e, "No se pudo guardar la asignación.");
      setError(detalle);
      toast.error(detalle);
    }
    finally { setSaving(false); }
  };
  const editar = (a: AsignacionOpcion) => {
    setEditing(a); setForm({ idDocente: a.idDocente, idsMaterias: [a.idMateria], idParalelo: a.idParalelo, idPeriodo: a.idPeriodo });
    document.getElementById("asignacion-form")?.scrollIntoView({ behavior: "smooth", block: "center" });
  };
  const eliminar = async (a: AsignacionOpcion) => {
    if (!window.confirm(`¿Eliminar la asignación de ${a.materia} · ${a.paralelo}?`)) return;
    try { await asignacionesApi.eliminar(a.idAsignacion); setLista(await asignacionesApi.mias()); toast.success("Asignación eliminada"); }
    catch (e) { toast.error(e instanceof ApiError ? e.message : "No se puede eliminar: la asignación tiene información académica relacionada."); }
  };

  return <section className="rounded-2xl border border-gray-200 bg-white shadow-sm">
    <div className="border-b border-gray-100 px-5 py-4"><div className="flex items-center gap-2"><BookOpen size={18} className="text-[#2E75B6]" /><h2 className="font-semibold text-[#1A1A1A]">Asignación de materias</h2></div><p className="mt-1 text-xs text-gray-500">Una misma persona puede dictar varias materias. Estas asignaciones alimentan Notas, Asistencia, Recursos, Reportes y Mensajes.</p></div>
    {error && <div role="alert" className="m-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-[#C62828]"><span className="flex min-w-0 items-start gap-2"><AlertCircle size={15} className="mt-0.5 flex-shrink-0" />{error}</span><Btn type="button" variant="secondary" size="sm" onClick={() => void cargar()} disabled={loading}>Reintentar</Btn></div>}
    {!loading && catalogos && catalogosVacios.length > 0 && (
      <div role="status" className="m-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-800">
        <span>Falta configurar: {catalogosVacios.join(", ")}.</span>
        <Btn type="button" variant="secondary" size="sm" onClick={() => void cargar()}>Actualizar catálogos</Btn>
      </div>
    )}
    {loading ? <div className="p-8 text-center text-sm text-gray-500"><Loader2 size={16} className="mr-2 inline animate-spin" />Cargando estructura académica…</div> : catalogos && <div className="grid gap-0 xl:grid-cols-[0.8fr,1.2fr]">
      <form id="asignacion-form" onSubmit={guardar} className="space-y-4 border-b border-gray-100 p-5 xl:border-b-0 xl:border-r">
        <div className="flex items-center justify-between"><p className="text-xs font-semibold uppercase tracking-wider text-gray-500">{editing ? "Editar asignación" : "Nueva asignación"}</p>{editing && <button type="button" onClick={reset} className="flex items-center gap-1 text-xs text-gray-500 hover:text-gray-800"><X size={13} />Cancelar edición</button>}</div>
        <div>
          <label htmlFor="asg-docente" className="mb-1 block text-xs font-semibold text-gray-600">Docente</label>
          <select id="asg-docente" required value={form.idDocente} disabled={catalogos.docentes.length === 0}
            onChange={e => setForm({ ...form, idDocente: e.target.value ? Number(e.target.value) : "" })}
            className="w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm disabled:bg-gray-100 disabled:text-gray-500">
            <option value="">{catalogos.docentes.length === 0 ? "No hay docentes activos" : "Seleccione…"}</option>
            {catalogos.docentes.map(d => <option key={d.idDocente} value={d.idDocente}>{d.nombre} · {d.email}</option>)}
          </select>
        </div>
        <div className="grid gap-3 sm:grid-cols-2">
          <div>
            <label htmlFor="asg-periodo" className="mb-1 block text-xs font-semibold text-gray-600">Período</label>
            <select id="asg-periodo" required value={form.idPeriodo} disabled={catalogos.periodos.length === 0}
              onChange={e => setForm({ ...form, idPeriodo: e.target.value ? Number(e.target.value) : "", idParalelo: "" })}
              className="w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm disabled:bg-gray-100 disabled:text-gray-500">
              <option value="">{catalogos.periodos.length === 0 ? "No hay períodos configurados" : "Seleccione…"}</option>
              {catalogos.periodos.map(p => <option key={p.idPeriodo} value={p.idPeriodo}>{etiquetaPeriodo(p)}{p.activo ? " · Activo" : ""}</option>)}
            </select>
          </div>
          <div>
            <label htmlFor="asg-paralelo" className="mb-1 block text-xs font-semibold text-gray-600">Curso y paralelo</label>
            <select id="asg-paralelo" required value={form.idParalelo} disabled={form.idPeriodo === "" || paralelos.length === 0}
              onChange={e => setForm({ ...form, idParalelo: e.target.value ? Number(e.target.value) : "" })}
              className="w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm disabled:bg-gray-100 disabled:text-gray-500">
              <option value="">{form.idPeriodo === "" ? "Seleccione primero un período" : paralelos.length === 0 ? "No hay paralelos para este período" : "Seleccione…"}</option>
              {paralelos.map(p => <option key={p.idParalelo} value={p.idParalelo}>{etiquetaParalelo(p)}</option>)}
            </select>
          </div>
        </div>
        <fieldset>
          <legend className="mb-2 text-xs font-semibold text-gray-600">Materia{editing ? "" : "s (puede seleccionar varias)"}</legend>
          <div className="max-h-48 space-y-1 overflow-y-auto rounded-lg border border-gray-200 p-2">
            {catalogos.materias.length === 0
              ? <p className="px-2 py-3 text-sm text-gray-500">No hay materias configuradas.</p>
              : catalogos.materias.map(m => <label key={m.idMateria} className="flex cursor-pointer items-center gap-2 rounded-md px-2 py-1.5 text-sm hover:bg-[#EAF2FB]"><input type={editing ? "radio" : "checkbox"} name={editing ? "materia" : undefined} checked={form.idsMaterias.includes(m.idMateria)} onChange={() => editing ? setForm({ ...form, idsMaterias: [m.idMateria] }) : toggleMateria(m.idMateria)} /> <span>{m.nombre}</span><span className="ml-auto text-[10px] text-gray-400">{m.codigo}</span></label>)}
          </div>
        </fieldset>
        <Btn disabled={saving || !formularioCompleto}>{saving ? <Loader2 size={14} className="animate-spin" /> : editing ? <Pencil size={14} /> : <CheckCircle2 size={14} />}{editing ? "Guardar cambios" : `Crear ${form.idsMaterias.length || ""} asignación(es)`}</Btn>
      </form>

      <div className="min-w-0 p-5">
        <div className="grid gap-2 sm:grid-cols-[1fr,auto,auto]"><label className="relative"><span className="sr-only">Buscar asignación</span><Search size={15} className="absolute left-3 top-2.5 text-gray-400" /><input value={query} onChange={e => setQuery(e.target.value)} placeholder="Buscar docente, materia o curso" className="w-full rounded-lg border border-gray-300 py-2 pl-9 pr-3 text-sm" /></label><select aria-label="Filtrar por docente" value={filtroDocente} onChange={e => setFiltroDocente(e.target.value)} className="rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm"><option value="">Todos los docentes</option>{catalogos.docentes.map(d => <option key={d.idDocente} value={d.idDocente}>{d.nombre}</option>)}</select><select aria-label="Filtrar por período" value={filtroPeriodo} onChange={e => setFiltroPeriodo(e.target.value)} className="rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm"><option value="">Todos los períodos</option>{catalogos.periodos.map(p => <option key={p.idPeriodo} value={p.idPeriodo}>{etiquetaPeriodo(p)}</option>)}</select></div>
        <div className="my-3 flex flex-wrap items-center justify-between gap-2 text-xs text-gray-500">
          <span>{gruposDocentes.length} docente{gruposDocentes.length === 1 ? "" : "s"} · {filtered.length} de {lista.length} asignaciones</span>
          <span className="rounded-full bg-[#EAF2FB] px-2.5 py-1 font-semibold text-[#1F4E79]">Conteo automático por materia</span>
        </div>
        {filtered.length === 0 ? <EmptyState icon={BookOpen} title="No hay asignaciones para los filtros seleccionados." /> : (
          <div className="space-y-2">
            {gruposVisibles.map(grupo => {
              const abierto = docentesAbiertos.has(grupo.idDocente);
              return (
                <article key={grupo.idDocente} className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm transition hover:border-sky-200 hover:shadow-md">
                  <button
                    type="button"
                    onClick={() => toggleDocente(grupo.idDocente)}
                    aria-expanded={abierto}
                    className="flex w-full items-center gap-3 px-3 py-3 text-left sm:px-4"
                  >
                    <span className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-[#1F4E79] to-[#2E75B6] text-xs font-bold text-white shadow-sm">
                      {iniciales(grupo.docente)}
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-semibold text-slate-900">{grupo.docente}</span>
                      <span className="mt-0.5 block text-[11px] text-slate-500">
                        {grupo.asignaciones.length} clase{grupo.asignaciones.length === 1 ? " asignada" : "s asignadas"}
                      </span>
                    </span>
                    <span className="flex flex-shrink-0 items-center gap-1.5 rounded-full border border-sky-200 bg-sky-50 px-2.5 py-1 text-xs font-bold text-[#1F4E79]">
                      <Layers3 size={13} aria-hidden="true" />
                      {grupo.materiasUnicas} materia{grupo.materiasUnicas === 1 ? "" : "s"}
                    </span>
                    <ChevronDown size={17} aria-hidden="true" className={`flex-shrink-0 text-slate-400 transition-transform ${abierto ? "rotate-180" : ""}`} />
                  </button>
                  {abierto && (
                    <div className="max-h-[28rem] overflow-y-auto border-t border-slate-100 bg-slate-50/70 p-2 sm:p-3">
                      <ul className="space-y-2">
                        {grupo.asignaciones.map(a => (
                          <li key={a.idAsignacion} className="grid gap-2 rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm sm:grid-cols-[minmax(0,1fr),minmax(0,1fr),auto] sm:items-center">
                            <div className="min-w-0">
                              <p className="truncate font-semibold text-slate-800">{a.materia}</p>
                              <p className="truncate text-xs text-slate-500">{a.paralelo}</p>
                            </div>
                            <span className={`w-fit rounded-full px-2 py-1 text-[11px] font-semibold ${a.periodoActivo ? "bg-emerald-50 text-emerald-700" : "bg-slate-100 text-slate-600"}`}>{a.periodo}</span>
                            <div className="flex justify-end gap-1">
                              <button type="button" onClick={() => editar(a)} aria-label={`Editar ${a.materia}`} className="rounded-lg p-2 text-[#2E75B6] hover:bg-[#EAF2FB]"><Pencil size={15} /></button>
                              <button type="button" onClick={() => void eliminar(a)} aria-label={`Eliminar ${a.materia}`} className="rounded-lg p-2 text-[#C62828] hover:bg-red-50"><Trash2 size={15} /></button>
                            </div>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}
                </article>
              );
            })}
            {totalPaginasDocentes > 1 && (
              <div className="flex flex-wrap items-center justify-between gap-3 pt-2">
                <p className="text-xs text-slate-500">Página {paginaDocentesSegura + 1} de {totalPaginasDocentes}</p>
                <div className="flex gap-2">
                  <Btn type="button" variant="secondary" size="sm" disabled={paginaDocentesSegura === 0} onClick={() => setPaginaDocentes(paginaDocentesSegura - 1)}>Anterior</Btn>
                  <Btn type="button" variant="secondary" size="sm" disabled={paginaDocentesSegura >= totalPaginasDocentes - 1} onClick={() => setPaginaDocentes(paginaDocentesSegura + 1)}>Siguiente</Btn>
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>}
  </section>;
}
