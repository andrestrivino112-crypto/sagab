import { api, apiBlob, apiForm } from "../../api/client";

import type { Pagina } from "../../api/sagab";

export type QuestionType = "OPCION_UNICA" | "SELECCION_MULTIPLE" | "VERDADERO_FALSO" | "RESPUESTA_CORTA" | "RESPUESTA_LARGA" | "COMPLETAR" | "RELACIONAR" | "ORDENAR" | "IMAGEN" | "ARCHIVO" | "FORMULA";
export interface Option { id: string; texto: string }
export interface StudentQuestion {
  id: string; tipo: QuestionType; enunciado: string; seccion: string | null; puntos: number;
  obligatoria: boolean; formula: string | null; idImagen: number | null; opciones: Option[]; columnaDerecha: Option[];
}
export interface Question extends StudentQuestion { correctas: string[]; sensibleMayusculas: boolean }
export interface EvaluationDraft {
  idAsignacion: number; titulo: string; descripcion: string; instrucciones: string; parcial: number;
  apertura: string; cierre: string; duracionMinutos: number; intentosMaximos: number;
  mezclarPreguntas: boolean; mezclarOpciones: boolean; mostrarCorrectas: boolean;
  publicacionResultados: "INMEDIATO" | "AL_CIERRE" | "MANUAL"; preguntas: Question[]; revision: number;
}
export interface Evaluation extends EvaluationDraft { idEvaluacion: number; idTarea: number | null; estado: "BORRADOR" | "PUBLICADA"; puntosTotales: number }
export interface EvaluationSummary {
  idEvaluacion: number; idTarea: number; titulo: string; materia: string; curso: string; parcial: number;
  estado: string; apertura: string; cierre: string; duracionMinutos: number; intentosMaximos: number;
  intentosRealizados: number; idIntentoActivo: number | null; finalizada: boolean; nota: number | null; estadoResultado: string; idUltimoIntento: number | null;
}
export interface Attempt {
  idIntento: number; idEvaluacion: number; titulo: string; instrucciones: string; numero: number;
  intentosMaximos: number; estado: "EN_CURSO" | "PENDIENTE_REVISION" | "CORREGIDO";
  iniciadoEn: string; venceEn: string; servidorAhora: string; entregadoEn: string | null; revision: number;
  preguntas: StudentQuestion[]; respuestas: Record<string, string[]>; puntos: Record<string, number>;
  pendientes: string[]; puntosTotales: number; puntosObtenidos: number | null; notaOficial: number | null;
  correctas: Record<string, string[]>; finalizada: boolean;
}
export interface ResultRow {
  idEstudiante: number; estudiante: string; estado: string; intentos: number; idIntento: number | null;
  iniciadoEn: string | null; entregadoEn: string | null; segundosUtilizados: number | null; nota: number | null; pendientes: number; idsIntentos: number[];
}
export interface Results {
  titulo: string; estudiantes: ResultRow[]; promedio: number | null;
  preguntas: { idPregunta: string; enunciado: string; corregidas: number; falladas: number }[];
  distribucion: Record<string, number>;
}

export const evaluations = {
  pagina: (id: number, q: string, estado: string, pagina: number) => {
    const params = new URLSearchParams({ q, pagina: String(pagina) });
    if (estado) params.set("estado", estado);
    return api<Pagina<Evaluation>>(`/api/evaluaciones/asignacion/${id}/pagina?${params}`);
  },
  hoja: (id?: number) => apiBlob(id ? `/api/evaluaciones/${id}/plantilla.html` : "/api/evaluaciones/plantilla.html"),
  imagenHoja: (id: number, archivo: number) => apiBlob(`/api/evaluaciones/${id}/plantilla/imagenes/${archivo}`),
  listar: (id: number) => api<Evaluation[]>(`/api/evaluaciones/asignacion/${id}`),
  crear: (body: EvaluationDraft) => api<Evaluation>("/api/evaluaciones", { method: "POST", body }),
  guardar: (id: number, body: EvaluationDraft) => api<Evaluation>(`/api/evaluaciones/${id}`, { method: "PUT", body }),
  publicar: (id: number) => api<Evaluation>(`/api/evaluaciones/${id}/publicar`, { method: "POST" }),
  duplicar: (id: number) => api<Evaluation>(`/api/evaluaciones/${id}/duplicar`, { method: "POST" }),
  estudiante: (id: number) => api<EvaluationSummary[]>(`/api/evaluaciones/estudiante/${id}`),
  iniciar: (id: number, solicitud: string) => api<Attempt>(`/api/evaluaciones/${id}/intentos`, { method: "POST", body: { solicitud } }),
  recuperar: (id: number) => api<Attempt>(`/api/evaluaciones/intentos/${id}`),
  respuestas: (id: number, revision: number, respuestas: Record<string, string[]>) => api<Attempt>(`/api/evaluaciones/intentos/${id}/respuestas`, { method: "PUT", body: { revision, respuestas } }),
  entregar: (id: number) => api<Attempt>(`/api/evaluaciones/intentos/${id}/entregar`, { method: "POST" }),
  finalizar: (id: number) => api<void>(`/api/evaluaciones/${id}/finalizar`, { method: "POST" }),
  resultadosPagina: async (id: number, q: string, estado: string, pagina: number) => {
    const params = new URLSearchParams({ q, pagina: String(pagina) });
    if (estado) params.set("estado", estado);
    const resultado = await api<{ filas: Pagina<ResultRow>; preguntas: Results["preguntas"];
      totales: { estudiantes: number; pendientes: number; promedio: number | null; distribucion: Record<string, number> } }>(
      `/api/evaluaciones/${id}/resultados/pagina?${params}`);
    return { ...resultado.filas, preguntas: resultado.preguntas, totales: resultado.totales };
  },
  revision: (id: number) => api<Attempt>(`/api/evaluaciones/intentos/${id}/revision`),
  revisar: (id: number, puntos: Record<string, number>, observacion: string) => api<Attempt>(`/api/evaluaciones/intentos/${id}/revision`, { method: "POST", body: { puntos, observacion } }),
  publicarResultados: (id: number) => api<void>(`/api/evaluaciones/${id}/resultados/publicar`, { method: "POST" }),
  exportar: (id: number, formato: "csv" | "pdf") => apiBlob(`/api/evaluaciones/${id}/resultados.${formato}`),
  imagen: (id: number, archivo: File) => { const form = new FormData(); form.set("archivo", archivo); return apiForm<{ idArchivo: number }>(`/api/evaluaciones/${id}/imagenes`, form); },
  archivo: (id: number, pregunta: string, archivo: File) => { const form = new FormData(); form.set("archivo", archivo); form.set("pregunta", pregunta); return apiForm<{ idArchivo: number }>(`/api/evaluaciones/intentos/${id}/archivos`, form); },
  descarga: (id: number) => api<{ url: string }>(`/api/evaluaciones/archivos/${id}/descarga`),
};

export const QUESTION_LABELS: Record<QuestionType, string> = {
  OPCION_UNICA: "Opción única", SELECCION_MULTIPLE: "Selección múltiple", VERDADERO_FALSO: "Verdadero o falso",
  RESPUESTA_CORTA: "Respuesta corta", RESPUESTA_LARGA: "Respuesta larga", COMPLETAR: "Completar espacios",
  RELACIONAR: "Relacionar columnas", ORDENAR: "Ordenar elementos", IMAGEN: "Pregunta con imagen",
  ARCHIVO: "Archivo adjunto", FORMULA: "Fórmula matemática",
};
export const evaluationError = (e: unknown) => e instanceof Error ? e.message : "No se pudo completar la operación.";
export const inputClass = "w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-sky-200 disabled:bg-slate-100";
export const formatDate = (value: string) => new Intl.DateTimeFormat("es-EC", { dateStyle: "medium", timeStyle: "short", timeZone: "America/Guayaquil" }).format(new Date(value));
export function newQuestion(tipo: QuestionType = "OPCION_UNICA"): Question {
  const opciones = ["OPCION_UNICA", "SELECCION_MULTIPLE", "ORDENAR", "IMAGEN", "VERDADERO_FALSO", "RELACIONAR"].includes(tipo)
    ? [{ id: "a", texto: tipo === "VERDADERO_FALSO" ? "Verdadero" : "Opción A" }, { id: "b", texto: tipo === "VERDADERO_FALSO" ? "Falso" : "Opción B" }] : [];
  return { id: crypto.randomUUID(), tipo, enunciado: "Nueva pregunta", seccion: "", puntos: 1, obligatoria: true,
    formula: "", idImagen: null, opciones, columnaDerecha: tipo === "RELACIONAR" ? [{ id: "x", texto: "Respuesta A" }, { id: "y", texto: "Respuesta B" }] : [],
    correctas: tipo === "ORDENAR" ? ["a", "b"] : tipo === "RELACIONAR" ? ["a:x", "b:y"] : opciones.length ? ["a"] : [], sensibleMayusculas: false };
}
