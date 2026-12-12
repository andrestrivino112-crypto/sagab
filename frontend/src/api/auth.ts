import { api, tokenStore } from "./client";

export type RolSistema = "SUPER_ADMIN" | "ADMIN" | "DOCENTE" | "REPRESENTANTE" | "AUDITOR" | "DECE" | "ESTUDIANTE";

/** Los dos roles que comparten las funciones operativas de Secretaría. */
export const esRolAdministrativo = (rol: RolSistema): boolean =>
  rol === "ADMIN" || rol === "SUPER_ADMIN";

export interface Sesion {
  accessToken: string;
  nombre: string;
  roles: RolSistema[];
  debeCambiarClave: boolean;
}

export async function login(usuario: string, password: string): Promise<Sesion> {
  const s = await api<Sesion>("/api/auth/login", {
    method: "POST",
    body: { usuario, password },
  });
  tokenStore.set(s.accessToken);
  return s;
}

export async function logout(): Promise<void> {
  // La petición captura el token antes de limpiar la sesión local. El cierre local no depende
  // de que el servidor o la red estén disponibles.
  const peticion = api<void>("/api/auth/logout", { method: "POST" });
  tokenStore.clear();
  try {
    await peticion;
  } catch {
    // Logout es siempre "best effort": el access token también caduca en pocos minutos.
  }
}

/** Permite pintar el login inmediatamente cuando no existe una sesión que recuperar. */
export function haySesionGuardada(): boolean {
  return Boolean(tokenStore.get());
}

/**
 * Reconstruye la sesión a partir del token ya guardado en sessionStorage — se llama al arrancar
 * la app (recarga de página, o al abrir el enlace directo a una ruta) para no forzar un nuevo
 * login mientras el token siga siendo válido. Si no hay token, o el backend lo rechaza (expiró),
 * devuelve null; client.ts ya se encarga de limpiar el token guardado en ese caso.
 */
export async function recuperarSesion(): Promise<Sesion | null> {
  const token = tokenStore.get();
  if (!token) return null;
  try {
    const info = await api<Omit<Sesion, "accessToken">>("/api/auth/me");
    return tokenStore.get() === token ? { accessToken: token, ...info } : null;
  } catch {
    return null;
  }
}

export async function cambiarClave(claveActual: string, claveNueva: string): Promise<void> {
  const respuesta = await api<{ accessToken: string }>("/api/auth/cambiar-clave", {
    method: "POST",
    body: { claveActual, claveNueva },
  });
  tokenStore.set(respuesta.accessToken);
}

export async function solicitarRecuperacion(identificador: string): Promise<void> {
  await api<void>("/api/auth/recuperacion/solicitar", {
    method: "POST",
    body: { identificador },
  });
}

export type TipoEnlaceCredencial = "activacion" | "recuperacion";

export async function completarCredencial(
  tipo: TipoEnlaceCredencial,
  token: string,
  claveNueva: string,
): Promise<void> {
  const ruta = tipo === "activacion"
    ? "/api/auth/activacion/completar"
    : "/api/auth/recuperacion/completar";
  await api<void>(ruta, { method: "POST", body: { token, claveNueva } });
}
