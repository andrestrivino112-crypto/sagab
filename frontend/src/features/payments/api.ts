import { api, apiForm } from "../../api/client";

export interface MonthlyTrend { mes: string; recaudado: number; emitido: number; pendiente: number; obligaciones: number; vencidas: number }
export interface PeriodComparison extends Omit<MonthlyTrend, "mes"> { periodo: string }
export interface FinancialAnalytics { meses: MonthlyTrend[]; periodos: PeriodComparison[] }
export interface PaymentJob { clave: string; tipo: string; estado: string; intentos: number; ultimoErrorCodigo: string | null }
export interface ReceiptAnalysis { idPago: number; estado: string; intentos: number; importeSugerido: number | null; fechaSugerida: string | null; referenciaSugerida: string | null; confianza: number | null; ultimoErrorCodigo: string | null }
export interface PensionPolicy { id: number; idPeriodo: number; idRubro: number; rubro: string; periodo: string; valorBase: number; mesInicio: string; mesFin: string; diaVencimiento: number; diasRecordatorio: number; automatica: boolean }
export interface PolicyRequest { id?: number; idPeriodo: number; idRubro: number; valorBase: number; mesInicio: string; mesFin: string; diaVencimiento: number; diasRecordatorio: number; automatica: boolean }
export interface Benefit { id: number; idPolitica: number; idEstudiante: number; estudiante: string; categoria: string; tipo: string; valor: number; mesInicio: string; mesFin: string }
export interface BankMovement { id: number; aliasCuenta: string; identificador: string; fecha: string; valor: number; moneda: string; referencia: string; codigoEstudiante: string | null; estado: string; idPago: number | null; idObligacion: number | null; sugerencias: { idObligacion: number; estudiante: string; rubro: string; mes: string; saldoPendiente: number; idPago: number | null; referenciaExacta: boolean }[] }
export interface FinancialSummary { recaudado: number; pendiente: number; vencido: number; pagosEnRevision: number; movimientosEnRevision: number; obligacionesVencidas: number }
export interface PaymentPreferences { estudiante: boolean; representante: boolean; admin: boolean; superAdmin: boolean }
const base = "/api/finanzas/automatizacion";
export const paymentAutomation = {
  tendencias: (desde: string, hasta: string) => api<FinancialAnalytics>(`${base}/tendencias?${new URLSearchParams({ desde, hasta })}`),
  trabajos: () => api<PaymentJob[]>(`${base}/operacion`),
  reintentarTrabajo: (clave: string) => api<void>(`${base}/operacion/reintentar`, { method: "POST", body: { clave } }),
  capacidades: () => api<{ ocrConfigurado: boolean; conciliacionAutomatica: boolean }>(`${base}/capacidades`),
  analisis: (id: number) => api<ReceiptAnalysis>(`/api/finanzas/analisis/${id}`),
  reintentarAnalisis: (id: number) => api<void>(`/api/finanzas/analisis/${id}/reintentar`, { method: "POST" }),
  politicas: () => api<PensionPolicy[]>(`${base}/politicas`),
  guardarPolitica: (body: PolicyRequest) => api<PensionPolicy>(`${base}/politicas`, { method: "POST", body }),
  beneficios: (id: number) => api<Benefit[]>(`${base}/beneficios?idPolitica=${id}`),
  guardarBeneficio: (body: Omit<Benefit, "id" | "estudiante">) => api<void>(`${base}/beneficios`, { method: "POST", body }),
  generar: (idPolitica: number, mes: string) => api<{ creadas: number; mes: string }>(`${base}/generar`, { method: "POST", body: { idPolitica, mes } }),
  importar: (alias: string, archivo: File) => { const form = new FormData(); form.set("aliasCuenta", alias); form.set("archivo", archivo); return apiForm<{ idImportacion: number; nuevos: number; reutilizados: number }>(`${base}/importaciones`, form); },
  movimientos: () => api<BankMovement[]>(`${base}/movimientos`),
  revisar: (id: number, confirmar: boolean, observaciones: string) => api<BankMovement>(`${base}/movimientos/${id}/revisar`, { method: "POST", body: { confirmar, observaciones } }),
  conciliar: (id: number, idObligacion: number, idPago?: number) => api<{ idPago: number }>(`${base}/movimientos/${id}/conciliar`, { method: "POST", body: { idObligacion, idPago } }),
  resumen: (desde: string, hasta: string) => api<FinancialSummary>(`${base}/resumen?${new URLSearchParams({ desde, hasta })}`),
  preferencias: () => api<PaymentPreferences>(`${base}/preferencias`),
  guardarPreferencias: (body: PaymentPreferences) => api<PaymentPreferences>(`${base}/preferencias`, { method: "POST", body }),
};
