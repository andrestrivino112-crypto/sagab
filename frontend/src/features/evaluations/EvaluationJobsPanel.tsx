import { useCallback, useEffect, useState } from "react";
import { api } from "../../api/client";
import { Btn } from "../../app/components/Btn";

type Job = { tipo: string; id_recurso: number; estado: string; intentos: number };
export function EvaluationJobsPanel() {
  const [jobs, setJobs] = useState<Job[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const load = useCallback(async () => {
    setBusy(true); setError(null);
    try { setJobs(await api<Job[]>("/api/evaluaciones/operacion")); }
    catch (e) { setError(e instanceof Error ? e.message : "No se pudo consultar la operación."); }
    finally { setBusy(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);
  return <details className="rounded-xl border border-slate-200 bg-white p-4 text-sm"><summary className="cursor-pointer font-semibold">Cierres automáticos · {jobs.length} con error</summary><div className="mt-3 space-y-3">
    {error && <p role="alert" className="text-red-700">{error}</p>}
    <Btn type="button" size="sm" variant="secondary" disabled={busy} onClick={() => void load()}>Actualizar trabajos</Btn>
    {jobs.map(job => <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-slate-50 p-3" key={`${job.tipo}-${job.id_recurso}`}><p>{job.tipo === "INTENTO" ? "Cierre de intento" : "Consolidación"} #{job.id_recurso} · {job.estado} · {job.intentos}/5</p><Btn type="button" size="sm" disabled={busy} onClick={() => { setBusy(true); void api(`/api/evaluaciones/operacion/${job.tipo}/${job.id_recurso}/reintentar`, { method: "POST" }).then(load).catch(e => { setError(e instanceof Error ? e.message : "No se pudo reintentar."); setBusy(false); }); }}>Reintentar</Btn></div>)}
    {!busy && !jobs.length && <p>No hay cierres fallidos.</p>}
  </div></details>;
}
