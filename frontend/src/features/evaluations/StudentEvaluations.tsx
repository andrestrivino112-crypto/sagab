import { useCallback, useEffect, useRef, useState } from "react";
import { ArrowLeft, CheckCircle2, ClipboardCheck, Clock, RefreshCw } from "lucide-react";
import { Btn } from "../../app/components/Btn";
import { Modal } from "../../app/components/Modal";
import { evaluations, evaluationError, formatDate, type Attempt, type EvaluationSummary } from "./api";
import { QuestionAnswer } from "./QuestionAnswer";

export function StudentEvaluations({ idEstudiante, puedeResponder }: { idEstudiante: number; puedeResponder: boolean }) {
  const [lista, setLista] = useState<EvaluationSummary[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [instrucciones, setInstrucciones] = useState<EvaluationSummary | null>(null);
  const [intento, setIntento] = useState<Attempt | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const cargar = useCallback(async () => {
    setCargando(true); setError(null);
    try { setLista(await evaluations.estudiante(idEstudiante)); }
    catch (e) { setError(evaluationError(e)); } finally { setCargando(false); }
  }, [idEstudiante]);
  useEffect(() => { void cargar(); }, [cargar]);
  const recuperar = async (id: number) => {
    setError(null); setOcupado(true);
    try { setIntento(await evaluations.recuperar(id)); } catch (e) { setError(evaluationError(e)); }
    finally { setOcupado(false); }
  };
  const iniciar = async () => {
    if (!instrucciones) return;
    setError(null); setOcupado(true);
    const key = `sagab:eval-start:${idEstudiante}:${instrucciones.idEvaluacion}:${instrucciones.intentosRealizados}`;
    let uuid = sessionStorage.getItem(key); if (!uuid) { uuid = crypto.randomUUID(); sessionStorage.setItem(key, uuid); }
    try { setIntento(await evaluations.iniciar(instrucciones.idEvaluacion, uuid)); setInstrucciones(null); }
    catch (e) { setError(evaluationError(e)); } finally { setOcupado(false); }
  };
  if (intento) return <StudentAttempt key={intento.idIntento} initial={intento} idEstudiante={idEstudiante} onClose={() => { setIntento(null); void cargar(); }} />;
  return <section className="space-y-5"><header className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-gradient-to-r from-[#143A5A] to-[#23749B] p-6 text-white"><div><h1 className="flex items-center gap-3 text-2xl font-bold"><ClipboardCheck />Evaluaciones</h1><p className="mt-2 text-sm text-sky-100">{puedeResponder ? "Tus próximos desafíos, intentos y resultados." : "Seguimiento de las evaluaciones del estudiante."}</p></div><Btn type="button" variant="secondary" onClick={() => void cargar()} disabled={cargando}><RefreshCw size={15} />Actualizar</Btn></header>
    {error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-800">{error}</p>}
    {cargando ? <p role="status" className="p-6">Cargando evaluaciones…</p> : !lista.length ? <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center"><ClipboardCheck className="mx-auto text-sky-700" size={32} /><h2 className="mt-3 font-semibold">Sin evaluaciones publicadas</h2><p className="mt-1 text-sm text-slate-500">Aquí aparecerán las evaluaciones de tus materias.</p></div> : <div className="grid gap-4 md:grid-cols-2">{lista.map(item => <article key={item.idEvaluacion} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"><p className="text-xs font-semibold uppercase tracking-wide text-sky-700">{item.materia} · Parcial {item.parcial}</p><h2 className="mt-2 text-lg font-bold text-[#143A5A]">{item.titulo}</h2><p className="mt-2 text-sm text-slate-600">{item.duracionMinutos} minutos · Intentos: {item.intentosRealizados}/{item.intentosMaximos}</p><p className="mt-2 text-xs text-slate-500">Abre: {formatDate(item.apertura)}<br />Cierra: {formatDate(item.cierre)}</p><p className="mt-3 text-sm font-semibold text-slate-700">{item.nota != null ? `Nota oficial: ${item.nota.toFixed(2)} / 10` : item.estadoResultado === "PENDIENTE_REVISION" ? "Pendiente de revisión docente" : item.finalizada ? "Resultado pendiente de publicación" : "Pendiente"}</p>{puedeResponder && <div className="mt-4 flex flex-wrap gap-2">{item.idIntentoActivo ? <Btn type="button" disabled={ocupado} onClick={() => void recuperar(item.idIntentoActivo!)}>Continuar intento</Btn> : !item.finalizada && item.intentosRealizados < item.intentosMaximos && <Btn type="button" disabled={ocupado} onClick={() => setInstrucciones(item)}>Ver instrucciones</Btn>}{item.idUltimoIntento && !item.idIntentoActivo && <Btn type="button" variant="secondary" disabled={ocupado} onClick={() => void recuperar(item.idUltimoIntento!)}>Ver último intento</Btn>}</div>}</article>)}</div>}
    {instrucciones && <Modal title={instrucciones.titulo} onClose={() => !ocupado && setInstrucciones(null)}><div className="space-y-4 text-sm text-slate-600"><p>Dispondrá de <strong>{instrucciones.duracionMinutos} minutos</strong>, hasta el cierre autorizado. El tiempo sigue avanzando aunque cierre la pestaña o pierda conexión.</p><p>Las respuestas se guardan automáticamente. Revise el indicador de guardado antes de salir. Podrá recuperar su intento desde esta pantalla.</p><p>Las preguntas de valoración humana requieren revisión docente. La nota se registra en el libro cuando finalice los intentos y corresponda publicarla.</p><Btn type="button" disabled={ocupado} onClick={() => void iniciar()}>{ocupado ? "Iniciando…" : "Comenzar intento"}</Btn></div></Modal>}
  </section>;
}

function StudentAttempt({ initial, idEstudiante, onClose }: { initial: Attempt; idEstudiante: number; onClose: () => void }) {
  const cacheKey = `sagab:attempt:${idEstudiante}:${initial.idIntento}`;
  const [intento, setIntento] = useState(initial);
  const [respuestas, setRespuestas] = useState<Record<string, string[]>>(() => {
    if (initial.estado !== "EN_CURSO") return initial.respuestas;
    try { const cached = JSON.parse(sessionStorage.getItem(cacheKey) ?? "null"); if (cached?.revision === initial.revision && cached.respuestas) return cached.respuestas; } catch { /* Borrador local inválido: prevalece servidor. */ }
    return initial.respuestas;
  });
  const [indice, setIndice] = useState(0);
  const [ahora, setAhora] = useState(() => Date.now());
  const [guardado, setGuardado] = useState("Respuestas recuperadas del servidor");
  const [error, setError] = useState<string | null>(null);
  const [confirmar, setConfirmar] = useState(false);
  const [ocupado, setOcupado] = useState(false);
  const [finalizar, setFinalizar] = useState(false);
  const actual = useRef(initial);
  const locales = useRef(respuestas);
  const firmaGuardada = useRef(JSON.stringify(initial.respuestas));
  const enVuelo = useRef<Promise<boolean> | null>(null);
  const [offset] = useState(() => Date.parse(initial.servidorAhora) - Date.now());
  const vencimientoAtendido = useRef(false);
  const vigente = useRef(true);
  useEffect(() => { vigente.current = true; return () => { vigente.current = false; }; }, []);
  const restantes = Math.max(0, Math.ceil((Date.parse(intento.venceEn) - ahora - offset) / 1000));
  const activa = intento.estado === "EN_CURSO";
  useEffect(() => { const timer = setInterval(() => setAhora(Date.now()), 1000); return () => clearInterval(timer); }, []);
  const persistir = useCallback(async (): Promise<boolean> => {
    if (enVuelo.current) return enVuelo.current;
    const source = actual.current; const datos = locales.current; const firma = JSON.stringify(datos);
    if (source.estado !== "EN_CURSO" || firma === firmaGuardada.current) return true;
    setGuardado("Guardando respuestas…");
    const proceso = (async () => {
      try {
        const nuevo = await evaluations.respuestas(source.idIntento, source.revision, datos);
        actual.current = nuevo; firmaGuardada.current = firma;
        if (vigente.current) { setIntento(nuevo); setError(null); setGuardado("Todas las respuestas guardadas"); }
        sessionStorage.setItem(cacheKey, JSON.stringify({ revision: nuevo.revision, respuestas: locales.current }));
        return true;
      } catch (e) { if (vigente.current) { setError(evaluationError(e)); setGuardado("Guardado pendiente. Se reintentará al recuperar conexión."); } return false; }
      finally { enVuelo.current = null; }
    })();
    enVuelo.current = proceso; return proceso;
  }, [cacheKey]);
  useEffect(() => {
    if (!activa) return;
    const timer = setTimeout(() => { void persistir(); }, 900);
    return () => clearTimeout(timer);
  }, [respuestas, activa, persistir]);
  useEffect(() => {
    if (!activa) return;
    const recuperarConexion = () => { void persistir(); };
    window.addEventListener("online", recuperarConexion);
    const timer = setInterval(recuperarConexion, 10_000);
    return () => { window.removeEventListener("online", recuperarConexion); clearInterval(timer); };
  }, [activa, persistir]);
  const entregar = useCallback(async (automatico = false) => {
    setOcupado(true);
    try {
      if (!automatico && !(await persistir())) return;
      if (enVuelo.current) await enVuelo.current;
      const nuevo = await evaluations.entregar(actual.current.idIntento);
      actual.current = nuevo;
      if (vigente.current) { setIntento(nuevo); setConfirmar(false); setError(null); setGuardado("Intento entregado"); }
      sessionStorage.removeItem(cacheKey);
    } catch (e) { if (vigente.current) setError(evaluationError(e)); }
    finally { if (vigente.current) setOcupado(false); }
  }, [persistir, cacheKey]);
  useEffect(() => {
    if (!activa || restantes > 0 || vencimientoAtendido.current) return;
    vencimientoAtendido.current = true; void entregar(true);
  }, [restantes, activa, entregar]);
  useEffect(() => {
    if (!activa) return;
    const proteger = (e: BeforeUnloadEvent) => { if (JSON.stringify(locales.current) !== firmaGuardada.current) e.preventDefault(); };
    window.addEventListener("beforeunload", proteger);
    return () => window.removeEventListener("beforeunload", proteger);
  }, [activa]);
  const cambiar = (id: string, value: string[]) => {
    const next = { ...locales.current, [id]: value }; locales.current = next; setRespuestas(next);
    try { sessionStorage.setItem(cacheKey, JSON.stringify({ revision: actual.current.revision, respuestas: next })); } catch { setGuardado("No se pudo conservar el borrador local. Compruebe el guardado en servidor."); }
  };
  const respondidas = intento.preguntas.filter(p => (respuestas[p.id] ?? []).some(v => v.trim())).length;
  const pregunta = intento.preguntas[indice];
  return <section className="space-y-5">
    <header className="sticky top-0 z-10 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm"><div className="flex flex-wrap items-center justify-between gap-3"><Btn type="button" variant="ghost" disabled={ocupado} onClick={() => { void persistir().then(ok => { if (ok || !activa) onClose(); }); }}><ArrowLeft size={15} />Mis evaluaciones</Btn><span className={`flex items-center gap-2 rounded-xl px-3 py-2 font-mono text-lg font-bold ${restantes < 60 && activa ? "bg-red-50 text-red-700" : "bg-sky-50 text-sky-900"}`} role="timer" aria-label="Tiempo restante"><Clock size={18} />{activa ? `${String(Math.floor(restantes / 60)).padStart(2, "0")}:${String(restantes % 60).padStart(2, "0")}` : "Entregado"}</span></div><h1 className="mt-2 text-xl font-bold text-[#143A5A]">{intento.titulo}</h1><p className="mt-1 text-xs text-slate-500">Intento {intento.numero}/{intento.intentosMaximos} · {respondidas}/{intento.preguntas.length} respondidas</p><progress value={respondidas} max={intento.preguntas.length || 1} className="mt-3 h-2 w-full accent-sky-700" /><p role="status" className="mt-1 text-xs text-slate-600">{guardado}</p></header>
    {error && <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-800"><p>{error}</p><button type="button" className="mt-2 font-semibold underline" onClick={() => { void persistir(); }}>Reintentar guardado</button>{restantes === 0 && <button type="button" className="ml-4 font-semibold underline" onClick={() => void entregar(true)}>Recuperar entrega del servidor</button>}</div>}
    <p className="whitespace-pre-wrap text-sm text-slate-600">{intento.instrucciones}</p>
    {!activa && <div className="rounded-2xl border border-emerald-200 bg-emerald-50 p-5"><h2 className="flex items-center gap-2 font-semibold text-emerald-900"><CheckCircle2 size={18} />Entrega registrada</h2><p className="mt-2 text-sm text-emerald-900">{intento.notaOficial != null ? `Nota oficial: ${intento.notaOficial.toFixed(2)} / 10. Registrada en el libro académico.` : intento.estado === "PENDIENTE_REVISION" ? "La nota definitiva está pendiente de revisión docente." : "El resultado se publicará conforme a la configuración de la evaluación."}</p>{!intento.finalizada && <div className="mt-3"><p className="mb-2 text-xs text-emerald-900">Puede volver al listado para usar otro intento o finalizar y consolidar los intentos realizados.</p><Btn type="button" disabled={ocupado} onClick={() => setFinalizar(true)}>Finalizar mis intentos</Btn></div>}</div>}
    <nav aria-label="Navegación entre preguntas" className="flex flex-wrap gap-2">{intento.preguntas.map((p, i) => <button key={p.id} type="button" aria-label={`Pregunta ${i + 1}${(respuestas[p.id] ?? []).some(v => v.trim()) ? ", respondida" : ", pendiente"}`} aria-current={indice === i ? "step" : undefined} onClick={() => setIndice(i)} className={`h-10 w-10 rounded-xl border text-sm font-semibold ${indice === i ? "border-sky-700 bg-sky-700 text-white" : (respuestas[p.id] ?? []).some(v => v.trim()) ? "border-emerald-300 bg-emerald-50 text-emerald-900" : "border-slate-200 bg-white"}`}>{i + 1}</button>)}</nav>
    {pregunta && <article className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-7"><p className="text-xs font-semibold uppercase tracking-wide text-sky-700">{pregunta.seccion || `Pregunta ${indice + 1}`} · {pregunta.puntos} puntos</p><h2 className="my-4 whitespace-pre-wrap text-lg font-semibold text-slate-800">{pregunta.enunciado} {pregunta.obligatoria && <span className="text-red-700" aria-label="Obligatoria">*</span>}</h2><QuestionAnswer question={pregunta} value={respuestas[pregunta.id] ?? []} onChange={v => cambiar(pregunta.id, v)} disabled={!activa || restantes === 0 || ocupado} intento={intento.idIntento} />{intento.correctas[pregunta.id]?.length > 0 && <p className="mt-4 rounded-xl bg-sky-50 p-3 text-sm text-sky-900">Solución: {intento.correctas[pregunta.id].map(id => pregunta.opciones.find(o => o.id === id)?.texto ?? id).join(", ")}</p>}</article>}
    <div className="flex flex-wrap justify-between gap-3"><Btn type="button" variant="secondary" disabled={indice === 0} onClick={() => setIndice(i => i - 1)}>Anterior</Btn>{indice < intento.preguntas.length - 1 ? <Btn type="button" onClick={() => setIndice(i => i + 1)}>Siguiente</Btn> : activa && <Btn type="button" disabled={ocupado || restantes === 0} onClick={() => setConfirmar(true)}>Entregar evaluación</Btn>}</div>
    {confirmar && <Modal title="Confirmar entrega" onClose={() => !ocupado && setConfirmar(false)}><p className="mb-4 text-sm">Respondió {respondidas} de {intento.preguntas.length} preguntas. Al confirmar, este intento quedará cerrado.</p><Btn type="button" disabled={ocupado} onClick={() => void entregar(false)}>{ocupado ? "Entregando…" : "Confirmar entrega"}</Btn></Modal>}
    {finalizar && <Modal title="Finalizar mis intentos" onClose={() => !ocupado && setFinalizar(false)}><p className="mb-4 text-sm">Ya no podrá iniciar recuperaciones en esta evaluación. Se consolidará el mejor intento cuando la revisión y la publicación estén completas.</p><Btn type="button" disabled={ocupado} onClick={() => { setOcupado(true); void evaluations.finalizar(intento.idEvaluacion).then(() => evaluations.recuperar(intento.idIntento)).then(nuevo => { setIntento(nuevo); actual.current = nuevo; setFinalizar(false); }).catch(e => setError(evaluationError(e))).finally(() => setOcupado(false)); }}>Confirmar finalización</Btn></Modal>}
  </section>;
}
