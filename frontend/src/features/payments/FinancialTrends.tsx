import { useEffect, useState } from "react";
import { paymentAutomation, type FinancialAnalytics } from "./api";
import { Btn } from "../../app/components/Btn";
const money = (n: number) => new Intl.NumberFormat("es-EC", { style: "currency", currency: "USD" }).format(n);
const rate = (overdue: number, total: number) => total ? `${(overdue * 100 / total).toFixed(1)} %` : "0 %";
const csvCell = (s: string | number) => `"${String(s).replace(/^[=+@-]/, "'$&").replace(/"/g, '""')}"`;
export function FinancialTrends({ desde, hasta }: { desde: string; hasta: string }) {
  const [data, setData] = useState<FinancialAnalytics | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let current = true; setData(null); setError(null);
    void paymentAutomation.tendencias(desde, hasta).then(d => { if (current) setData(d); }).catch(e => { if (current) setError(e instanceof Error ? e.message : "No se pudieron consultar las tendencias."); });
    return () => { current = false; };
  }, [desde, hasta]);
  const exportCsv = () => {
    if (!data) return;
    const rows: (string | number)[][] = [["Tipo", "Periodo", "Recaudado", "Emitido", "Saldo actual", "Obligaciones", "Vencidas"]];
    data.meses.forEach(m => rows.push(["Mes", m.mes, m.recaudado, m.emitido, m.pendiente, m.obligaciones, m.vencidas]));
    data.periodos.forEach(p => rows.push(["Año lectivo", p.periodo, p.recaudado, p.emitido, p.pendiente, p.obligaciones, p.vencidas]));
    const url = URL.createObjectURL(new Blob(["\uFEFF" + rows.map(r => r.map(csvCell).join(",")).join("\r\n")], { type: "text/csv;charset=utf-8" }));
    const a = document.createElement("a"); a.href = url; a.download = "tendencias-financieras.csv"; a.click(); setTimeout(() => URL.revokeObjectURL(url), 1000);
  };
  return <div className="space-y-4 rounded-xl border border-slate-200 p-4"><div className="flex flex-wrap items-center justify-between gap-3"><h3 className="font-semibold">Tendencias y comparación</h3><Btn type="button" size="sm" variant="secondary" disabled={!data} onClick={exportCsv}>Exportar tendencias</Btn></div>
    {error && <p role="alert" className="text-sm text-red-700">{error}</p>}{!data && !error && <p role="status" className="text-sm">Cargando tendencias…</p>}
    {data && <><p className="text-xs text-slate-500">Ingresos recibidos en el rango seleccionado. Los saldos y la proporción de obligaciones vencidas muestran su estado actual, por mes de emisión.</p>
      <div className="space-y-3" aria-label="Recaudación mensual">{data.meses.map(m => <div className="grid items-center gap-2 text-sm sm:grid-cols-[5rem_1fr_7rem]" key={m.mes}><span>{m.mes.slice(0, 7)}</span><progress className="h-3 w-full accent-sky-700" aria-label={`Recaudado en ${m.mes.slice(0, 7)}`} max={Math.max(1, ...data.meses.map(x => x.recaudado))} value={m.recaudado} /><span className="text-right font-mono">{money(m.recaudado)}</span></div>)}</div>
      <div className="overflow-x-auto"><table className="w-full text-left text-sm"><caption className="mb-2 text-left font-medium">Comparación por año lectivo · últimos 10</caption><thead><tr>{["Año", "Emitido", "Confirmado", "Saldo", "Obligaciones vencidas"].map(h => <th className="p-2" key={h}>{h}</th>)}</tr></thead><tbody>{data.periodos.map(p => <tr className="border-t" key={p.periodo}><td className="p-2">{p.periodo}</td><td className="p-2">{money(p.emitido)}</td><td className="p-2">{money(p.recaudado)}</td><td className="p-2">{money(p.pendiente)}</td><td className="p-2">{rate(p.vencidas, p.obligaciones)} ({p.vencidas}/{p.obligaciones})</td></tr>)}</tbody></table>{!data.periodos.length && <p className="p-3 text-sm text-slate-500">Sin obligaciones registradas.</p>}</div>
    </>}
  </div>;
}
