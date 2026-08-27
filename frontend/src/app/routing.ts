import type { RolSistema } from "../api/auth";

/** Destino inicial seguro de cada rol después de autenticar o recargar la raíz. */
export const pantallaInicial = (rol: RolSistema): string =>
  rol === "REPRESENTANTE" || rol === "ESTUDIANTE"
    ? "/parent"
    : rol === "DECE"
      ? "/deceSeguimiento"
      : "/dashboard";
