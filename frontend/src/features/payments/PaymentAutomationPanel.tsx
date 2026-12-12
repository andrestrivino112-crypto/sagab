import { FinancialTrends } from "./FinancialTrends";
import { PaymentJobsPanel } from "./PaymentJobsPanel";
import { useCallback, useEffect, useState } from "react";
import type { FieldValues, Path, UseFormReturn } from "react-hook-form";
import { z } from "zod";
import { ArrowLeftRight, CalendarClock, Download, Plus, RefreshCw } from "lucide-react";
import { asignaciones, finanzas, type AsignacionCatalogos, type RubroResponse } from "../../api/sagab";
import { Btn } from "../../app/components/Btn";
import { Modal } from "../../app/components/Modal";
import { Campo, CONTROL, MensajeError } from "../../forms/Campo";
import { aNumero, archivo, entero, mes, numero, opcional, seleccion } from "../../forms/reglas";
import { aplicarErroresApi, useFormulario } from "../../forms/useFormulario";
import { paymentAutomation as service, type BankMovement, type FinancialSummary, type PensionPolicy, type PolicyRequest, type PaymentPreferences, type Benefit } from "./api";

const campo = "w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-sky-200";
const fecha = () => new Date().toLocaleDateString("en-CA", { timeZone: "America/Guayaquil" });
const errorText = (e: unknown) => e instanceof Error ? e.message : "No se pudo completar la operación financiera.";
const dinero = (n: number) => new Intl.NumberFormat("es-EC", { style: "currency", currency: "USD" }).format(n);

export function PaymentAutomationPanel({ idEstudiante }: { idEstudiante?: number }) {
  const [tab, setTab] = useState<"resumen" | "pensiones" | "conciliacion">("resumen");
  const [politicas, setPoliticas] = useState<PensionPolicy[]>([]);
  const [movimientos, setMovimientos] = useState<BankMovement[]>([]);
  const [resumen, setResumen] = useState<FinancialSummary | null>(null);
  const [preferencias, setPreferencias] = useState<PaymentPreferences | null>(null);
  const [desde, setDesde] = useState(() => `${fecha().slice(0, 7)}-01`);
  const [hasta, setHasta] = useState(fecha);
  const [ocr, setOcr] = useState(false);
  const [cargando, setCargando] = useState(true);
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const [editor, setEditor] = useState<PensionPolicy | "nueva" | null>(null);
  const [beneficio, setBeneficio] = useState<PensionPolicy | null>(null);
  const [generar, setGenerar] = useState<PensionPolicy | null>(null);
  const [revision, setRevision] = useState<{ movimiento: BankMovement; aprobar: boolean } | null>(null);
  const [conciliar, setConciliar] = useState<BankMovement | null>(null);
  const cargar = useCallback(async () => {
    setCargando(true); setError(null);
    try { const [p, m, r, prefs, capacidades] = await Promise.all([service.politicas(), service.movimientos(), service.resumen(desde, hasta), service.preferencias(), service.capacidades()]); setOcr(capacidades.ocrConfigurado); setPoliticas(p); setMovimientos(m); setResumen(r); setPreferencias(prefs); }
    catch (e) { setError(errorText(e)); } finally { setCargando(false); }
  }, [desde, hasta]);
  useEffect(() => { void cargar(); }, [cargar]);
  /** Devuelve null si salió bien, o el error para que el formulario lo muestre en sus campos. */
  const operar = async (accion: () => Promise<unknown>, mensaje: string): Promise<unknown> => {
    setOcupado(true); setError(null); setAviso(null);
    try { await accion(); setAviso(mensaje); await cargar(); return null; } catch (e) { setError(errorText(e)); return e ?? true; } finally { setOcupado(false); }
  };
  const exportar = () => {
    if (!resumen) return;
    const texto = `\uFEFFDesde,Hasta,Recaudado,Pendiente,Vencido,Pagos en revision,Movimientos en revision\r\n${desde},${hasta},${resumen.recaudado},${resumen.pendiente},${resumen.vencido},${resumen.pagosEnRevision},${resumen.movimientosEnRevision}\r\n`;
    const url = URL.createObjectURL(new Blob([texto], { type: "text/csv;charset=utf-8" })); const link = document.createElement("a"); link.href = url; link.download = `resumen-financiero-${desde}-${hasta}.csv`; link.click(); setTimeout(() => URL.revokeObjectURL(url), 1000);
  };
  return <section className="space-y-4 rounded-2xl border border-sky-200 bg-white p-4 sm:p-5">
    <div className="flex flex-wrap items-center justify-between gap-3"><div><h2 className="text-lg font-bold text-[#143A5A]">Finanzas y pensiones</h2><p className="mt-1 text-sm text-slate-500">Generación mensual, beneficios y conciliación autorizada.</p></div><Btn type="button" variant="secondary" onClick={() => void cargar()} disabled={cargando}><RefreshCw size={14} />Actualizar</Btn></div>
    <div className="flex flex-wrap gap-2" role="tablist" aria-label="Gestión financiera">{([['resumen', 'Resumen'], ['pensiones', 'Pensiones y beneficios'], ['conciliacion', 'Conciliación bancaria']] as const).map(([id, label]) => <button key={id} type="button" role="tab" aria-selected={tab === id} onClick={() => setTab(id)} className={`rounded-xl px-4 py-2 text-sm font-semibold ${tab === id ? "bg-[#1F4E79] text-white" : "bg-slate-100 text-slate-700"}`}>{label}</button>)}</div>
    {error && <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-800">{error}</p>}{aviso && <p role="status" className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-900">{aviso}</p>}{cargando && <p role="status" className="text-sm text-slate-500">Actualizando información…</p>}
    {tab === "resumen" && <><div className="flex flex-wrap items-end gap-3"><label className="text-sm">Desde<input className={`${campo} mt-1`} type="date" value={desde} onChange={e => setDesde(e.target.value)} /></label><label className="text-sm">Hasta<input className={`${campo} mt-1`} type="date" min={desde} value={hasta} onChange={e => setHasta(e.target.value)} /></label><Btn type="button" variant="secondary" onClick={exportar} disabled={!resumen}><Download size={14} />Exportar CSV</Btn></div>{resumen && <div className="grid gap-3 sm:grid-cols-3">{[["Recaudado", dinero(resumen.recaudado)], ["Saldo pendiente", dinero(resumen.pendiente)], ["Saldo vencido", dinero(resumen.vencido)], ["Pagos en revisión", resumen.pagosEnRevision], ["Movimientos por conciliar", resumen.movimientosEnRevision], ["Obligaciones vencidas", resumen.obligacionesVencidas]].map(([label, value]) => <div className="rounded-xl bg-slate-50 p-4" key={label}><p className="text-xs font-semibold text-slate-500">{label}</p><p className="mt-1 text-xl font-bold text-[#143A5A]">{value}</p></div>)}</div>}{preferencias && <div className="rounded-xl border border-slate-200 p-4"><h3 className="text-sm font-semibold">Avisos automáticos por rol</h3><div className="my-3 flex flex-wrap gap-4">{([['estudiante', 'Estudiantes'], ['representante', 'Representantes'], ['admin', 'Secretaría'], ['superAdmin', 'Superadministradores']] as const).map(([key, label]) => <label key={key} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={preferencias[key]} onChange={e => setPreferencias(p => p && ({ ...p, [key]: e.target.checked }))} />{label}</label>)}</div><Btn type="button" size="sm" variant="secondary" disabled={ocupado} onClick={() => void operar(() => service.guardarPreferencias(preferencias), "Preferencias guardadas.")}>Guardar preferencias</Btn></div>}</>}
    {tab === "pensiones" && <><div className="flex items-center justify-between gap-3"><p className="text-sm text-slate-600">Los cambios de tarifa se aplican a nuevas obligaciones. Se conservan los cargos históricos.</p><Btn type="button" onClick={() => setEditor("nueva")}><Plus size={15} />Configurar pensión</Btn></div>{!politicas.length ? <p className="rounded-xl border border-dashed p-6 text-center text-sm text-slate-500">Aún no hay políticas de pensión configuradas.</p> : politicas.map(p => <article key={p.id} className="rounded-xl border border-slate-200 p-4"><div className="flex flex-wrap justify-between gap-3"><div><h3 className="font-semibold text-[#143A5A]">{p.rubro} · {p.periodo}</h3><p className="mt-1 text-sm text-slate-600">{dinero(p.valorBase)} · {p.mesInicio.slice(0, 7)} a {p.mesFin.slice(0, 7)} · Vence el día {p.diaVencimiento}</p><p className="mt-1 text-xs text-slate-500">Generación automática: {p.automatica ? "Activada" : "Desactivada"}</p></div><div className="flex flex-wrap gap-2"><Btn type="button" size="sm" variant="secondary" onClick={() => setEditor(p)}>Editar política</Btn><Btn type="button" size="sm" variant="secondary" onClick={() => setBeneficio(p)}>Becas y descuentos</Btn><Btn type="button" size="sm" onClick={() => setGenerar(p)}><CalendarClock size={14} />Generar mes</Btn></div></div></article>)}</>}
    {tab === "conciliacion" && <><p className="rounded-xl bg-amber-50 p-3 text-sm text-amber-950">El CSV y el comprobante requieren verificación con la fuente bancaria. La importación conserva los movimientos en revisión. El OCR {ocr ? "está configurado y solo aporta sugerencias" : "está deshabilitado"}. La conexión bancaria automática está deshabilitada.</p><ImportarMovimientos ocupado={ocupado} onImportar={(alias, archivo) => operar(async () => { const r = await service.importar(alias, archivo); setAviso(`${r.nuevos} movimientos nuevos; ${r.reutilizados} ya existentes.`); }, "Importación procesada. Los movimientos siguen pendientes de validación.")} /><p className="overflow-x-auto text-xs text-slate-500">Cabecera UTF-8: identificador,fecha,valor,moneda,referencia,codigo_estudiante · Fecha YYYY-MM-DD · USD · decimal con punto</p><div className="overflow-x-auto"><table className="w-full text-left text-sm"><caption className="sr-only">Movimientos bancarios importados</caption><thead className="bg-slate-50"><tr>{["Fecha", "Cuenta / referencia", "Importe", "Estado", "Acción"].map(h => <th key={h} className="p-3">{h}</th>)}</tr></thead><tbody>{movimientos.map(m => <tr key={m.id} className="border-t border-slate-100"><td className="p-3">{m.fecha}</td><td className="p-3"><span className="block">{m.aliasCuenta}</span><span className="text-xs text-slate-500">{m.referencia}</span></td><td className="p-3 font-mono">{dinero(m.valor)}</td><td className="p-3">{m.estado.replace(/_/g, " ")}</td><td className="p-3"><div className="flex flex-wrap gap-2">{m.estado === "EN_REVISION" && <><Btn type="button" size="sm" variant="secondary" onClick={() => setRevision({ movimiento: m, aprobar: true })}>Verificar con banco</Btn><Btn type="button" size="sm" variant="ghost" onClick={() => setRevision({ movimiento: m, aprobar: false })}>Rechazar</Btn></>}{m.estado === "VALIDADO" && <Btn type="button" size="sm" onClick={() => setConciliar(m)}><ArrowLeftRight size={14} />Conciliar</Btn>}{m.estado === "CONCILIADO" && <span className="text-xs text-emerald-800">Pago #{m.idPago} · Obligación #{m.idObligacion}</span>}</div></td></tr>)}</tbody></table>{!movimientos.length && <p className="p-6 text-center text-sm text-slate-500">Sin movimientos importados.</p>}</div></>}
    {tab === "resumen" && <FinancialTrends key={`${desde}:${hasta}:${resumen?.recaudado}:${resumen?.pendiente}`} desde={desde} hasta={hasta} />}
    <PaymentJobsPanel />
    {editor && <PolicyEditor initial={editor === "nueva" ? null : editor} onClose={() => setEditor(null)} onSave={async r => { const fallo = await operar(() => service.guardarPolitica(r), "Política guardada."); if (!fallo) setEditor(null); return fallo; }} ocupado={ocupado} />}
    {beneficio && <BenefitEditor policy={beneficio} idEstudiante={idEstudiante} onClose={() => setBeneficio(null)} onSave={async r => { const fallo = await operar(() => service.guardarBeneficio(r), "Beneficio autorizado para futuros cargos."); if (!fallo) setBeneficio(null); return fallo; }} ocupado={ocupado} />}
    {generar && <GenerarMes politica={generar} ocupado={ocupado} onClose={() => setGenerar(null)} onGenerar={async m => { const fallo = await operar(() => service.generar(generar.id, `${m}-01`), "Generación completada. Los cargos existentes se conservaron sin duplicar."); if (!fallo) setGenerar(null); return fallo; }} />}
    {revision && <RevisarMovimiento {...revision} ocupado={ocupado} onClose={() => setRevision(null)} onRevisar={async texto => { const fallo = await operar(() => service.revisar(revision.movimiento.id, revision.aprobar, texto), "Revisión registrada."); if (!fallo) setRevision(null); return fallo; }} />}
    {conciliar && <ConciliarMovimiento movimiento={conciliar} ocupado={ocupado} onClose={() => setConciliar(null)} onConciliar={async (obligacion, pago) => { const fallo = await operar(() => service.conciliar(conciliar.id, obligacion, pago), "Movimiento conciliado. El saldo fue actualizado."); if (!fallo) setConciliar(null); return fallo; }} />}
  </section>;
}

/** Pinta en el formulario el error devuelto por la API (por campo y en general). */
function mostrarFallo<T extends FieldValues>(form: UseFormReturn<T>, fallo: unknown, alias: Record<string, Path<T>> = {}) {
  if (fallo) form.setError("root", { message: aplicarErroresApi(form, fallo, alias, errorText(fallo)) });
}

const esquemaImportacion = z.object({
  alias: z.string().regex(/^[A-Za-z0-9_-]{2,60}$/, "De 2 a 60 caracteres: letras, números, guion o guion bajo"),
  archivo: archivo({ extensiones: [".csv"], maxMb: 5 }),
});

function ImportarMovimientos({ ocupado, onImportar }: { ocupado: boolean; onImportar: (alias: string, archivo: File) => Promise<unknown> }) {
  const form = useFormulario<{ alias: string; archivo: FileList | null | undefined }>(esquemaImportacion, { alias: "", archivo: null });
  const { register, formState: { errors, isValid } } = form;
  const enviar = form.handleSubmit(async v => mostrarFallo(form, await onImportar(v.alias, v.archivo![0]), { aliasCuenta: "alias" }));
  return <form className="grid items-start gap-3 sm:grid-cols-3" onSubmit={enviar} noValidate>
    <Campo label="Alias institucional de cuenta" error={errors.alias?.message}><input className={CONTROL} placeholder="cuenta-colegio" {...register("alias")} /></Campo>
    <Campo label="Movimientos CSV" error={errors.archivo?.message}><input className={CONTROL} type="file" accept=".csv,text/csv" {...register("archivo")} /></Campo>
    <div className="sm:pt-6"><Btn type="submit" disabled={ocupado || !isValid}>Importar para revisión</Btn></div>
    <MensajeError>{errors.root?.message}</MensajeError>
  </form>;
}

function GenerarMes({ politica, ocupado, onClose, onGenerar }: { politica: PensionPolicy; ocupado: boolean; onClose: () => void; onGenerar: (mes: string) => Promise<unknown> }) {
  const desde = politica.mesInicio.slice(0, 7);
  const hasta = fecha().slice(0, 7);
  const form = useFormulario<{ mes: string }>(z.object({
    mes: mes.refine(v => v === "" || (v >= desde && v <= hasta), `Elija un mes entre ${desde} y ${hasta}`),
  }), { mes: hasta }, { mode: "all" });
  const { register, formState: { errors, isValid } } = form;
  const enviar = form.handleSubmit(async v => mostrarFallo(form, await onGenerar(v.mes)));
  return <Modal title={`Generar pensiones · ${politica.periodo}`} onClose={() => !ocupado && onClose()}><form className="space-y-4" onSubmit={enviar} noValidate>
    <p className="text-sm text-slate-600">Se generarán obligaciones para estudiantes activos del período, con los beneficios autorizados. Puede repetir esta operación sin duplicar cargos.</p>
    <Campo label="Mes" error={errors.mes?.message}><input className={CONTROL} type="month" min={desde} max={hasta} {...register("mes")} /></Campo>
    <MensajeError>{errors.root?.message}</MensajeError>
    <Btn type="submit" disabled={ocupado || !isValid}>Confirmar generación</Btn>
  </form></Modal>;
}

function RevisarMovimiento({ movimiento, aprobar, ocupado, onClose, onRevisar }: { movimiento: BankMovement; aprobar: boolean; ocupado: boolean; onClose: () => void; onRevisar: (observaciones: string) => Promise<unknown> }) {
  const form = useFormulario<{ observaciones: string }>(z.object({ observaciones: opcional(500) }), { observaciones: "" });
  const { register, formState: { errors } } = form;
  const enviar = form.handleSubmit(async v => mostrarFallo(form, await onRevisar(v.observaciones)));
  return <Modal title={aprobar ? "Confirmar verificación bancaria" : "Rechazar movimiento"} onClose={() => !ocupado && onClose()}><form className="space-y-4" onSubmit={enviar} noValidate>
    <p className="text-sm text-slate-600">{aprobar ? `Confirme que verificó en una fuente bancaria independiente la recepción de ${dinero(movimiento.valor)} con referencia ${movimiento.referencia}.` : "El movimiento permanecerá registrado como rechazado."}</p>
    <Campo label="Observación (opcional)" error={errors.observaciones?.message}><textarea className={CONTROL} maxLength={500} {...register("observaciones")} /></Campo>
    <MensajeError>{errors.root?.message}</MensajeError>
    <Btn type="submit" disabled={ocupado || Boolean(errors.observaciones)}>Confirmar decisión</Btn>
  </form></Modal>;
}

const esquemaConciliacion = z.object({
  idObligacion: entero(1, Number.MAX_SAFE_INTEGER),
  idPago: z.union([z.literal(""), entero(1, Number.MAX_SAFE_INTEGER)]),
});

function ConciliarMovimiento({ movimiento, ocupado, onClose, onConciliar }: { movimiento: BankMovement; ocupado: boolean; onClose: () => void; onConciliar: (idObligacion: number, idPago?: number) => Promise<unknown> }) {
  const form = useFormulario<{ idObligacion: string; idPago: string }>(esquemaConciliacion, { idObligacion: "", idPago: "" });
  const { register, setValue, formState: { errors, isValid } } = form;
  const enviar = form.handleSubmit(async v => mostrarFallo(form, await onConciliar(Number(v.idObligacion), v.idPago ? Number(v.idPago) : undefined)));
  return <Modal title="Aplicar movimiento validado" onClose={() => !ocupado && onClose()}><form className="space-y-4" onSubmit={enviar} noValidate>
    <p className="text-sm">Importe confirmado: <strong>{dinero(movimiento.valor)}</strong>. Revise el estudiante y la obligación; el servidor valida el saldo y el uso único del movimiento.</p>
    {movimiento.sugerencias.map((s, i) => <button key={`${s.idObligacion}-${i}`} type="button" className="block w-full rounded-xl border border-sky-200 bg-sky-50 p-3 text-left text-sm" onClick={() => {
      setValue("idObligacion", String(s.idObligacion), { shouldValidate: true });
      setValue("idPago", s.idPago ? String(s.idPago) : "", { shouldValidate: true });
    }}>{s.estudiante} · {s.rubro} · {s.mes.slice(0, 7)} · Saldo {dinero(s.saldoPendiente)}{s.referenciaExacta && " · Referencia coincidente"}</button>)}
    <Campo label="ID de obligación" error={errors.idObligacion?.message}><input className={CONTROL} type="number" min={1} {...register("idObligacion")} /></Campo>
    <Campo label="ID de pago en revisión, si corresponde" error={errors.idPago?.message}><input className={CONTROL} type="number" min={1} {...register("idPago")} /></Campo>
    <MensajeError>{errors.root?.message}</MensajeError>
    <Btn type="submit" disabled={ocupado || !isValid}>Confirmar conciliación</Btn>
  </form></Modal>;
}

// Mismas reglas que PaymentAutomationRequests.PolicyRequest.
const esquemaPolitica = z.object({
  idPeriodo: seleccion, idRubro: seleccion, valorBase: numero(0, 999999.99), mesInicio: mes, mesFin: mes,
  diaVencimiento: entero(1, 31), diasRecordatorio: entero(0, 30), automatica: z.boolean(),
}).superRefine((v, ctx) => {
  if (v.mesInicio && v.mesFin && v.mesFin < v.mesInicio) ctx.addIssue({ code: "custom", path: ["mesFin"], message: "El último mes no puede ser anterior al primero" });
}, { when: () => true });
type PoliticaData = z.input<typeof esquemaPolitica>;

function PolicyEditor({ initial, onClose, onSave, ocupado }: { initial: PensionPolicy | null; onClose: () => void; onSave: (r: PolicyRequest) => Promise<unknown>; ocupado: boolean }) {
  const [catalogos, setCatalogos] = useState<AsignacionCatalogos | null>(null);
  const [rubros, setRubros] = useState<RubroResponse[]>([]);
  const [error, setError] = useState<string | null>(null);
  const actual = fecha().slice(0, 7);
  const form = useFormulario<PoliticaData>(esquemaPolitica, {
    idPeriodo: initial ? String(initial.idPeriodo) : "", idRubro: initial ? String(initial.idRubro) : "",
    valorBase: initial ? String(initial.valorBase) : "", mesInicio: initial?.mesInicio.slice(0, 7) ?? actual,
    mesFin: initial?.mesFin.slice(0, 7) ?? actual, diaVencimiento: String(initial?.diaVencimiento ?? 10),
    diasRecordatorio: String(initial?.diasRecordatorio ?? 3), automatica: initial?.automatica ?? false,
  });
  const { register, setValue, formState: { errors, isValid } } = form;
  useEffect(() => { void Promise.all([asignaciones.catalogos(), finanzas.rubros()]).then(([c, r]) => { setCatalogos(c); setRubros(r.filter(x => x.tipo === "PENSION")); }).catch(e => setError(errorText(e))); }, []);
  // Las opciones llegan después: se repite el valor para que el select lo muestre.
  useEffect(() => {
    if (!initial || !catalogos) return;
    setValue("idPeriodo", String(initial.idPeriodo)); setValue("idRubro", String(initial.idRubro));
  }, [catalogos, initial, setValue]);
  const enviar = form.handleSubmit(async v => mostrarFallo(form, await onSave({
    id: initial?.id, idPeriodo: Number(v.idPeriodo), idRubro: Number(v.idRubro), valorBase: aNumero(v.valorBase),
    mesInicio: `${v.mesInicio}-01`, mesFin: `${v.mesFin}-01`, diaVencimiento: Number(v.diaVencimiento),
    diasRecordatorio: Number(v.diasRecordatorio), automatica: v.automatica,
  } as PolicyRequest)));
  return <Modal title={initial ? "Editar política de pensión" : "Configurar pensión"} onClose={() => !ocupado && onClose()}><form className="space-y-4" onSubmit={enviar} noValidate>
    {error && <p role="alert" className="text-red-700">{error}</p>}
    <Campo label="Período" error={errors.idPeriodo?.message}><select className={CONTROL} {...register("idPeriodo")}><option value="">Seleccione…</option>{catalogos?.periodos.filter(p => !initial || p.idPeriodo === initial.idPeriodo).map(p => <option key={p.idPeriodo} value={p.idPeriodo}>{p.etiqueta}</option>)}</select></Campo>
    <Campo label="Rubro de pensión" error={errors.idRubro?.message}><select className={CONTROL} {...register("idRubro", { onChange: e => { const r = rubros.find(x => x.idRubro === Number(e.target.value)); if (r) setValue("valorBase", String(r.valor), { shouldValidate: true }); } })}><option value="">Seleccione…</option>{rubros.filter(r => !initial || r.idRubro === initial.idRubro).map(r => <option key={r.idRubro} value={r.idRubro}>{r.nombre}</option>)}</select></Campo>
    <Campo label="Valor mensual" error={errors.valorBase?.message}><input className={CONTROL} type="number" min="0" max="999999.99" step="0.01" {...register("valorBase")} /></Campo>
    <div className="grid gap-3 sm:grid-cols-2">
      <Campo label="Primer mes" error={errors.mesInicio?.message}><input className={CONTROL} type="month" {...register("mesInicio", { deps: ["mesFin"] })} /></Campo>
      <Campo label="Último mes" error={errors.mesFin?.message}><input className={CONTROL} type="month" {...register("mesFin")} /></Campo>
      <Campo label="Día de vencimiento" error={errors.diaVencimiento?.message}><input className={CONTROL} type="number" min={1} max={31} {...register("diaVencimiento")} /></Campo>
      <Campo label="Días de aviso previo" error={errors.diasRecordatorio?.message}><input className={CONTROL} type="number" min={0} max={30} {...register("diasRecordatorio")} /></Campo>
    </div>
    <label className="flex items-center gap-2 text-sm"><input type="checkbox" {...register("automatica")} />Autorizar generación mensual y recordatorios automáticos</label>
    <MensajeError>{errors.root?.message}</MensajeError>
    <Btn type="submit" disabled={ocupado || !isValid}>Guardar política</Btn>
  </form></Modal>;
}

const esquemaBeneficio = (maximoFijo: number) => z.object({
  categoria: z.string(), tipo: z.string(), valor: z.string(), desde: mes, hasta: mes,
}).superRefine((v, ctx) => {
  const r = numero(0, v.tipo === "PORCENTAJE" ? 100 : maximoFijo).safeParse(v.valor);
  if (!r.success) ctx.addIssue({ code: "custom", path: ["valor"], message: r.error.issues[0].message });
  if (v.desde && v.hasta && v.hasta < v.desde) ctx.addIssue({ code: "custom", path: ["hasta"], message: "No puede ser anterior a «Desde»" });
}, { when: () => true });

function BenefitEditor({ policy, idEstudiante, onClose, onSave, ocupado }: { policy: PensionPolicy; idEstudiante?: number; onClose: () => void; onSave: (r: Omit<Benefit, "id" | "estudiante">) => Promise<unknown>; ocupado: boolean }) {
  const [lista, setLista] = useState<Benefit[]>([]);
  const [error, setError] = useState<string | null>(null);
  const form = useFormulario<z.input<ReturnType<typeof esquemaBeneficio>>>(esquemaBeneficio(policy.valorBase),
    { categoria: "BECA", tipo: "PORCENTAJE", valor: "", desde: policy.mesInicio.slice(0, 7), hasta: policy.mesFin.slice(0, 7) });
  const { register, formState: { errors, isValid } } = form;
  useEffect(() => { void service.beneficios(policy.id).then(setLista).catch(e => setError(errorText(e))); }, [policy.id]);
  const enviar = form.handleSubmit(async v => {
    if (idEstudiante) mostrarFallo(form, await onSave({ idPolitica: policy.id, idEstudiante, categoria: v.categoria, tipo: v.tipo, valor: aNumero(v.valor), mesInicio: `${v.desde}-01`, mesFin: `${v.hasta}-01` } as Omit<Benefit, "id" | "estudiante">), { mesInicio: "desde", mesFin: "hasta" });
  });
  return <Modal title="Becas y descuentos autorizados" onClose={() => !ocupado && onClose()}><form className="space-y-4" onSubmit={enviar} noValidate>
    {error && <p role="alert" className="text-red-700">{error}</p>}
    <p className="text-sm text-slate-600">{idEstudiante ? `Estudiante seleccionado en el estado de cuenta: #${idEstudiante}.` : "Seleccione primero un estudiante en la búsqueda del estado de cuenta para autorizar su beneficio."}</p>
    <div className="grid gap-3 sm:grid-cols-2">
      <Campo label="Categoría" error={errors.categoria?.message}><select className={CONTROL} {...register("categoria")}><option value="BECA">Beca</option><option value="DESCUENTO">Descuento</option></select></Campo>
      <Campo label="Tipo" error={errors.tipo?.message}><select className={CONTROL} {...register("tipo", { deps: ["valor"] })}><option value="PORCENTAJE">Porcentaje</option><option value="FIJO">Importe fijo</option></select></Campo>
      <Campo label="Valor" error={errors.valor?.message}><input className={CONTROL} type="number" min="0" step="0.01" {...register("valor")} /></Campo>
      <Campo label="Desde" error={errors.desde?.message}><input className={CONTROL} type="month" {...register("desde", { deps: ["hasta"] })} /></Campo>
      <Campo label="Hasta" error={errors.hasta?.message}><input className={CONTROL} type="month" {...register("hasta")} /></Campo>
    </div>
    <MensajeError>{errors.root?.message}</MensajeError>
    <Btn type="submit" disabled={ocupado || !idEstudiante || !isValid}>Autorizar beneficio</Btn>
    <div className="border-t border-slate-100 pt-3"><h3 className="text-sm font-semibold">Beneficios existentes</h3>{lista.length ? lista.map(b => <p key={b.id} className="mt-2 text-xs text-slate-600">{b.estudiante} · {b.categoria} · {b.valor}{b.tipo === "PORCENTAJE" ? "%" : " USD"} · {b.mesInicio.slice(0, 7)} a {b.mesFin.slice(0, 7)}</p>) : <p className="mt-2 text-xs text-slate-500">Sin beneficios configurados.</p>}</div>
  </form></Modal>;
}
