import { useCallback, useEffect, useState } from "react";
import { paymentAutomation, type PaymentJob } from "./api";
import { Btn } from "../../app/components/Btn";

export function PaymentJobsPanel() {
  const [jobs, setJobs] = useState<PaymentJob[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const load = useCallback(async () => {
    setBusy(true); setError(null);
    try { setJobs(await paymentAutomation.trabajos()); }
    catch (e) { setError(e instanceof Error ? e.message : "No se pudo consultar la automatización."); }
    finally { setBusy(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);
  return <details className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-sm">
    <summary className="cursor-pointer font-semibold">Automatizaciones financieras · {jobs.length} pendientes o con error</summary>
    <div className="mt-3 space-y-3">{error && <p role="alert" className="text-red-700">{error}</p>}
      <Btn type="button" size="sm" variant="secondary" disabled={busy} onClick={() => void load()}>Actualizar trabajos</Btn>
      {jobs.map(job => <div key={job.clave} className="flex flex-wrap items-center justify-between gap-3 rounded-xl bg-white p-3">
        <p>{job.tipo === "PENSION" ? "Generación de pensiones" : "Recordatorios"} · {job.estado} · {job.intentos}/5 intentos<br /><span className="text-xs text-slate-500">{job.clave}</span></p>
        {["ERROR", "AGOTADO"].includes(job.estado) && <Btn type="button" size="sm" disabled={busy} onClick={() => { setBusy(true); void paymentAutomation.reintentarTrabajo(job.clave).then(load).catch(e => { setError(e instanceof Error ? e.message : "No se pudo reintentar."); setBusy(false); }); }}>Reintentar</Btn>}
      </div>)}
      {!busy && !jobs.length && <p>No hay trabajos pendientes ni fallidos.</p>}
    </div>
  </details>;
}
