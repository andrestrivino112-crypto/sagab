import { useCallback, useEffect, useState } from "react";
import { paymentAutomation, type ReceiptAnalysis } from "./api";
import { Btn } from "../../app/components/Btn";

export function ReceiptAnalysisPanel({ idPago }: { idPago: number }) {
  const [analysis, setAnalysis] = useState<ReceiptAnalysis | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const load = useCallback(async () => {
    setBusy(true); setError(null);
    try { setAnalysis(await paymentAutomation.analisis(idPago)); }
    catch (e) { setError(e instanceof Error ? e.message : "No se pudo consultar el análisis."); }
    finally { setBusy(false); }
  }, [idPago]);
  useEffect(() => { void load(); }, [load]);
  const retry = async () => {
    setBusy(true); setError(null);
    try { await paymentAutomation.reintentarAnalisis(idPago); await load(); }
    catch (e) { setError(e instanceof Error ? e.message : "No se pudo solicitar otro análisis."); }
    finally { setBusy(false); }
  };
  return <div className="space-y-3 text-sm">
    <p className="rounded-xl bg-amber-50 p-3 text-amber-950">Las sugerencias OCR ayudan a revisar el documento. Confirme la recepción del dinero con una fuente bancaria independiente antes de aprobar el pago.</p>
    {error && <p role="alert" className="text-red-700">{error}</p>}
    {busy && <p role="status">Consultando análisis…</p>}
    {analysis && <><p>Estado: <strong>{analysis.estado.replace(/_/g, " ")}</strong> · Intentos: {analysis.intentos}/5</p>
      {analysis.estado === "NO_CONFIGURADO" && <p>El proveedor OCR está deshabilitado. Puede revisar el comprobante y verificar el movimiento bancario manualmente.</p>}
      {analysis.estado === "ANALIZADO" && <dl className="grid grid-cols-2 gap-3 rounded-xl bg-slate-50 p-4">
        <dt>Importe sugerido</dt><dd>{analysis.importeSugerido == null ? "Sin identificar" : `$${analysis.importeSugerido.toFixed(2)}`}</dd>
        <dt>Fecha sugerida</dt><dd>{analysis.fechaSugerida ?? "Sin identificar"}</dd>
        <dt>Referencia sugerida</dt><dd className="break-all">{analysis.referenciaSugerida ?? "Sin identificar"}</dd>
        <dt>Confianza declarada</dt><dd>{analysis.confianza == null ? "Sin identificar" : `${Math.round(analysis.confianza * 100)} %`}</dd>
      </dl>}
      {["ERROR", "AGOTADO"].includes(analysis.estado) && <Btn type="button" disabled={busy} onClick={() => void retry()}>Reintentar análisis</Btn>}
    </>}
    <Btn type="button" variant="secondary" disabled={busy} onClick={() => void load()}>Actualizar estado</Btn>
  </div>;
}
