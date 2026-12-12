import { api } from "../../api/client";

export interface ClaseVirtual {
  idClase: number;
  idAsignacion: number;
  titulo: string;
  descripcion: string | null;
  inicio: string;
  fin: string;
  estado: "PROGRAMADA" | "EN_CURSO" | "FINALIZADA" | "CANCELADA";
  materia: string;
  docente: string;
  paralelo: string;
  idParalelo: number;
  actividadPosterior: string | null;
  version: number;
  ingresosSolicitados: number;
  recordatorioEstado: string;
}

export interface GuardarClase {
  idAsignacion: number;
  titulo: string;
  descripcion?: string;
  inicio: string;
  fin: string;
  version?: number;
}

export interface ProveedorVideo {
  proveedor: "DESHABILITADO" | "JAAS";
  configurado: boolean;
  mensaje: string;
}

export interface AccesoVideo {
  proveedor: "JAAS";
  dominio: string;
  sala: string;
  jwt: string;
  expiraEn: string;
  moderador: boolean;
  url: string;
}

export const aulasVirtuales = {
  listar: (desde: string, hasta: string, idEstudiante?: number) => {
    const query = new URLSearchParams({ desde, hasta });
    if (idEstudiante != null) query.set("idEstudiante", String(idEstudiante));
    return api<ClaseVirtual[]>(`/api/aulas-virtuales?${query}`);
  },
  proveedor: () => api<ProveedorVideo>("/api/aulas-virtuales/proveedor"),
  guardar: (datos: GuardarClase, id?: number) => api<ClaseVirtual>(`/api/aulas-virtuales${id == null ? "" : `/${id}`}`, {
    method: id == null ? "POST" : "PUT", body: datos,
  }),
  cancelar: (clase: ClaseVirtual) => api<ClaseVirtual>(`/api/aulas-virtuales/${clase.idClase}/cancelar`, {
    method: "POST", body: { version: clase.version },
  }),
  actividad: (id: number, actividadPosterior: string) => api<ClaseVirtual>(`/api/aulas-virtuales/${id}/actividad`, {
    method: "PATCH", body: { actividadPosterior },
  }),
  reintentarRecordatorios: (id: number) => api<void>(`/api/aulas-virtuales/${id}/recordatorios/reintentar`, { method: "POST" }),
  acceso: (id: number) => api<AccesoVideo>(`/api/aulas-virtuales/${id}/acceso`, { method: "POST" }),
};
